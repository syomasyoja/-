import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

public class HelloWorldGUI extends JFrame {
    private static final int TEXT_FILE_LIMIT = 512 * 1024;
    private static final Pattern PACKAGE_PATTERN = Pattern.compile(
            "(?m)^\\s*package\\s+([A-Za-z_$][\\w$]*(?:\\.[A-Za-z_$][\\w$]*)*)\\s*;");

    private final CardLayout messageCards = new CardLayout();
    private final JPanel messagePages = new JPanel(messageCards);
    private final CardLayout viewCards = new CardLayout();
    private final JPanel views = new JPanel(viewCards);
    private final JTextArea fileText = new JTextArea();
    private final JTextArea outputText = new JTextArea();
    private final JLabel fileTitle = new JLabel(" ");
    private final JButton runButton = new JButton("実行");
    private final JButton saveButton = new JButton("保存");
    private final JButton expandEditorButton = new JButton("書くスペースを広げる");
    private final JTextField searchField = new JTextField(12);
    private final JButton findButton = new JButton("検索");
    private JSplitPane editorAndOutput;
    private Path currentFile;

    private final javax.swing.undo.UndoManager undo = new javax.swing.undo.UndoManager();
    private String savedText = "";
    private boolean loading;
    private final java.util.List<Object> syntaxTags = new java.util.ArrayList<>();
    private static final java.util.regex.Pattern SYNTAX = java.util.regex.Pattern.compile(
            "(?s)/\\*.*?\\*/|//[^\\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\b(?:public|private|protected|static|final|class|interface|enum|record|void|int|long|double|float|boolean|char|byte|new|return|if|else|for|while|switch|case|break|continue|try|catch|finally|throw|throws|import|package|extends|implements|this|super|null|true|false|var)\\b");

    private void highlightSyntax() {
        javax.swing.text.Highlighter highlighter = fileText.getHighlighter();
        for (Object tag : syntaxTags) highlighter.removeHighlight(tag);
        syntaxTags.clear();
        if (currentFile == null || !currentFile.toString().endsWith(".java")) return;
        String text = fileText.getText();
        if (text.length() > 100000) return;
        java.util.regex.Matcher matcher = SYNTAX.matcher(text);
        while (matcher.find()) {
            String token = matcher.group();
            java.awt.Color color = token.startsWith("/") ? new java.awt.Color(48, 66, 57)
                    : token.startsWith("\"") || token.startsWith("'") ? new java.awt.Color(76, 57, 47)
                    : new java.awt.Color(49, 55, 79);
            try {
                syntaxTags.add(highlighter.addHighlight(matcher.start(), matcher.end(),
                        new javax.swing.text.DefaultHighlighter.DefaultHighlightPainter(color)));
            } catch (javax.swing.text.BadLocationException ignored) { }
        }
    }
    private void updateTitle() {
        boolean dirty = !fileText.getText().equals(savedText);
        String name = currentFile == null ? "無題" : currentFile.getFileName().toString();
        fileTitle.setText((dirty ? "●  " : "   ") + name);
        setTitle("Java Studio — " + name + (dirty ? " *" : ""));
    }
    private boolean confirmDiscard() {
        if (fileText.getText().equals(savedText)) return true;
        int answer = javax.swing.JOptionPane.showConfirmDialog(this, "変更を保存しますか？",
                "未保存の変更", javax.swing.JOptionPane.YES_NO_CANCEL_OPTION);
        if (answer == javax.swing.JOptionPane.YES_OPTION) return saveCurrentFile();
        return answer == javax.swing.JOptionPane.NO_OPTION;
    }
    private void newDocument() {
        if (!confirmDiscard()) return;
        loading = true;
        currentFile = null;
        fileText.setText("");
        savedText = "";
        undo.discardAllEdits();
        loading = false;
        updateTitle();
        viewCards.show(views, "file");
        fileText.requestFocusInWindow();
    }
    private void installEditorActions() {
        javax.swing.Timer syntaxTimer = new javax.swing.Timer(250, e -> highlightSyntax());
        syntaxTimer.setRepeats(false);
        fileText.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { syntaxTimer.restart(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { syntaxTimer.restart(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { syntaxTimer.restart(); }
        });
        fileText.getDocument().addUndoableEditListener(e -> { if (!loading) undo.addEdit(e.getEdit()); });
        fileText.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void changed() { if (!loading) updateTitle(); }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { changed(); }
        });
        bind("control S", "save", () -> saveCurrentFile());
        bind("control Z", "undo", () -> { if (undo.canUndo()) undo.undo(); });
        bind("control Y", "redo", () -> { if (undo.canRedo()) undo.redo(); });
        bind("control N", "new", this::newDocument);
        bind("control O", "open", this::chooseExternalFile);
        bind("control F", "find", () -> { searchField.requestFocusInWindow(); searchField.selectAll(); });
        bind("F5", "run", this::runCurrentFile);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            public void windowClosing(java.awt.event.WindowEvent e) { if (confirmDiscard()) dispose(); }
        });
    }
    private void bind(String key, String name, Runnable action) {
        getRootPane().getInputMap(javax.swing.JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(javax.swing.KeyStroke.getKeyStroke(key), name);
        getRootPane().getActionMap().put(name, new javax.swing.AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent e) { action.run(); }
        });
    }
    private static final java.awt.Color BG = new java.awt.Color(30, 33, 39);
    private static final java.awt.Color PANEL = new java.awt.Color(39, 43, 51);
    private static final java.awt.Color FG = new java.awt.Color(220, 225, 234);
    private static final java.awt.Color ACCENT = new java.awt.Color(83, 171, 255);
    private final JLabel status = new JLabel("  準備完了     UTF-8");

    public HelloWorldGUI() {
        super("Java Studio");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1180, 760);
        setMinimumSize(new java.awt.Dimension(760, 480));
        applyAppIcon();
        fileText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 16));
        fileText.setBackground(BG);
        fileText.setForeground(FG);
        fileText.setCaretColor(ACCENT);
        fileText.setTabSize(4);
        fileText.setMargin(new java.awt.Insets(12, 12, 12, 12));
        outputText.setEditable(false);
        outputText.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        outputText.setBackground(BG);
        outputText.setForeground(FG);
        fileTitle.setForeground(FG);
        fileTitle.setBackground(PANEL);
        fileTitle.setOpaque(true);
        fileTitle.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JTextArea lines = new JTextArea("1");
        lines.setEditable(false);
        lines.setFocusable(false);
        lines.setFont(fileText.getFont());
        lines.setBackground(PANEL);
        lines.setForeground(new java.awt.Color(140, 150, 165));
        lines.setMargin(new java.awt.Insets(12, 8, 12, 8));
        fileText.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void update() {
                StringBuilder numbers = new StringBuilder();
                for (int i = 1; i <= fileText.getLineCount(); i++) numbers.append(i).append((char) 10);
                lines.setText(numbers.toString());
            }
            public void insertUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { update(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { update(); }
        });
        fileText.addCaretListener(e -> {
            try {
                int pos = fileText.getCaretPosition();
                int line = fileText.getLineOfOffset(pos);
                status.setText("  行 " + (line + 1) + "  列 " + (pos - fileText.getLineStartOffset(line) + 1) + "     UTF-8     Java");
            } catch (javax.swing.text.BadLocationException ignored) { }
        });
        JScrollPane editor = new JScrollPane(fileText);
        editor.setRowHeaderView(lines);
        JLabel consoleTitle = new JLabel("  コンソール");
        consoleTitle.setForeground(FG);
        consoleTitle.setOpaque(true);
        consoleTitle.setBackground(PANEL);
        consoleTitle.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        JPanel console = new JPanel(new BorderLayout());
        console.add(consoleTitle, BorderLayout.NORTH);
        console.add(new JScrollPane(outputText), BorderLayout.CENTER);
        editorAndOutput = new JSplitPane(JSplitPane.VERTICAL_SPLIT, editor, console);
        editorAndOutput.setResizeWeight(0.76);
        editorAndOutput.setDividerLocation(480);
        JPanel filePage = new JPanel(new BorderLayout());
        filePage.add(fileTitle, BorderLayout.NORTH);
        filePage.add(editorAndOutput, BorderLayout.CENTER);
        views.add(filePage, "file");
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, filePane(), views);
        split.setDividerLocation(250);
        split.setResizeWeight(0.18);
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(PANEL);
        JLabel brand = new JLabel("  Java Studio  ");
        brand.setForeground(ACCENT);
        brand.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        top.add(brand, BorderLayout.WEST);
        top.add(editorToolbar(), BorderLayout.CENTER);
        status.setOpaque(true);
        status.setBackground(new java.awt.Color(35, 83, 132));
        status.setForeground(java.awt.Color.WHITE);
        add(top, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        installEditorActions();
        Path initial = projectRoot().resolve("src/HelloWorldGUI.java");
        if (Files.isRegularFile(initial)) openFile(initial);
        setLocationRelativeTo(null);
    }

    private JPanel editorToolbar() {
        saveButton.addActionListener(event -> saveCurrentFile());
        runButton.addActionListener(event -> runCurrentFile());
        expandEditorButton.addActionListener(event -> toggleEditorSpace());
        findButton.addActionListener(event -> findText());
        searchField.addActionListener(event -> findText());

        JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT)); buttons.setBackground(PANEL); expandEditorButton.setText("コンソール切替"); for (JButton button : new JButton[] {saveButton, runButton, expandEditorButton, findButton}) { button.setBackground(new java.awt.Color(55,62,73)); button.setForeground(FG); }
        JButton newButton = new JButton("新規");
        newButton.addActionListener(e -> newDocument());
        JButton undoButton = new JButton("元に戻す");
        undoButton.setToolTipText("Ctrl+Z");
        undoButton.addActionListener(e -> { if (undo.canUndo()) undo.undo(); });
        JButton redoButton = new JButton("やり直す");
        redoButton.setToolTipText("Ctrl+Y");
        redoButton.addActionListener(e -> { if (undo.canRedo()) undo.redo(); });
        buttons.add(newButton);
        buttons.add(undoButton);
        buttons.add(redoButton);
        buttons.add(saveButton);
        buttons.add(runButton);
        buttons.add(expandEditorButton);
        buttons.add(searchField);
        buttons.add(findButton);
        return buttons;
    }

    private void findText() {
        viewCards.show(views, "file");
        String query = searchField.getText();
        if (query.isEmpty()) {
            return;
        }

        String text = fileText.getText();
        int start = fileText.getCaretPosition();
        int match = text.indexOf(query, start);
        if (match < 0) {
            match = text.indexOf(query);
        }
        if (match < 0) {
            return;
        }

        fileText.requestFocusInWindow();
        fileText.select(match, match + query.length());
    }

    private void toggleEditorSpace() {
        viewCards.show(views, "file");
        boolean visible = editorAndOutput.getBottomComponent().isVisible();
        editorAndOutput.getBottomComponent().setVisible(!visible);
        if (!visible) editorAndOutput.setDividerLocation(0.76);
        editorAndOutput.revalidate();
    }

    private void showMessage(boolean forward) {
        viewCards.show(views, "messages");
        if (forward) {
            messageCards.next(messagePages);
        } else {
            messageCards.previous(messagePages);
        }
    }

    private JPanel filePane() {
        JButton openExternal = new JButton("ファイルを開く…");
        openExternal.addActionListener(event -> chooseExternalFile());

        JPanel panel = new JPanel(new BorderLayout());
        JPanel explorerTools = new JPanel(new java.awt.GridLayout(0, 1, 0, 4));
        explorerTools.setBackground(PANEL);
        explorerTools.add(openExternal);
        JButton ecoButton = new JButton("生態系シミュレーター");
        ecoButton.setBackground(new java.awt.Color(37, 108, 72));
        ecoButton.setForeground(FG);
        ecoButton.addActionListener(e -> {
            EcoStudio studio = new EcoStudio();
            studio.setVisible(true);
        });
        explorerTools.add(ecoButton);
        panel.add(explorerTools, BorderLayout.NORTH);
        panel.add(fileTree(), BorderLayout.CENTER);
        return panel;
    }

    private void chooseExternalFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("外部のテキストファイルを開く");
        chooser.setCurrentDirectory(Paths.get(System.getProperty("user.home")).toFile());
        FileNameExtensionFilter textFilter = new FileNameExtensionFilter(
                "テキストファイル", "txt", "md", "java", "json", "csv", "log", "xml", "properties");
        chooser.addChoosableFileFilter(textFilter);
        chooser.setFileFilter(textFilter);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath();
        openFile(path);
    }

    private JScrollPane fileTree() {
        FileNode root = new FileNode(projectRoot());
        root.loadChildren();
        JTree tree = new JTree(new DefaultTreeModel(root)); tree.setBackground(PANEL); javax.swing.tree.DefaultTreeCellRenderer renderer = new javax.swing.tree.DefaultTreeCellRenderer(); renderer.setBackgroundNonSelectionColor(PANEL); renderer.setTextNonSelectionColor(FG); tree.setCellRenderer(renderer);
        tree.setRootVisible(true);
        tree.setShowsRootHandles(true);
        tree.expandPath(new TreePath(root));
        tree.addTreeWillExpandListener(new TreeWillExpandListener() {
            @Override
            public void treeWillExpand(TreeExpansionEvent event) {
                Object selected = event.getPath().getLastPathComponent();
                if (selected instanceof FileNode node) {
                    node.loadChildren();
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) {
            }
        });
        tree.addTreeSelectionListener(this::openSelectedFile);

        JScrollPane pane = new JScrollPane(tree);
        pane.setBorder(BorderFactory.createTitledBorder("エクスプローラー"));
        return pane;
    }

    private void openSelectedFile(TreeSelectionEvent event) {
        if (event.getNewLeadSelectionPath() == null) {
            return;
        }
        Object selected = event.getNewLeadSelectionPath().getLastPathComponent();
        if (!(selected instanceof FileNode node) || Files.isDirectory(node.path)) {
            return;
        }
        openFile(node.path);
    }

    private void openFile(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        if (normalized.equals(currentFile)) return;
        if (!confirmDiscard()) return;
        loading = true;
        currentFile = normalized;
        fileTitle.setText(currentFile.getFileName().toString());
        fileText.setText(readText(currentFile));
        fileText.setCaretPosition(0);
        savedText = fileText.getText();
        undo.discardAllEdits();
        loading = false;
        updateTitle();
        viewCards.show(views, "file");
    }

    private boolean saveCurrentFile() {
        if (currentFile == null) {
            JFileChooser chooser = new JFileChooser(projectRoot().resolve("src").toFile());
            chooser.setDialogTitle("Javaファイルを保存");
            chooser.setFileFilter(new FileNameExtensionFilter("Javaファイル", "java"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return false;
            }
            Path selected = chooser.getSelectedFile().toPath();
            if (!selected.toString().toLowerCase().endsWith(".java")) {
                selected = Paths.get(selected.toString() + ".java");
            }
            currentFile = selected.toAbsolutePath().normalize();
        }

        try {
            Files.writeString(currentFile, fileText.getText(), StandardCharsets.UTF_8);
            fileTitle.setText(currentFile.getFileName().toString());
            savedText = fileText.getText();
            updateTitle();
            appendOutput("保存しました: " + currentFile);
            return true;
        } catch (IOException ex) {
            appendOutput("保存できませんでした: " + ex.getMessage());
            return false;
        }
    }

    private void runCurrentFile() {
        viewCards.show(views, "file");
        if (currentFile == null) {
            appendOutput("実行するJavaファイルを開いてください。");
            return;
        }
        if (!saveCurrentFile()) {
            return;
        }
        runButton.setEnabled(false);
        outputText.setText("");
        appendOutput("実行: " + currentFile.getFileName());

        SwingWorker<Void, String> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                runJavaFile(currentFile, chunk -> publish(chunk));
                return null;
            }

            @Override
            protected void process(List<String> chunks) {
                for (String chunk : chunks) {
                    appendOutput(chunk);
                }
            }

            @Override
            protected void done() {
                runButton.setEnabled(true);
            }
        };
        worker.execute();
    }

    private void runJavaFile(Path source, Consumer<String> publisher) {
        Path root = projectRoot();
        Path sourceRoot = root.resolve("src");
        Path outputDir = root.resolve("bin");
        List<String> command = new ArrayList<>();
        command.add("javac");
        command.add("-encoding");
        command.add("UTF-8");
        command.add("-d");
        command.add(outputDir.toString());

        if (source.startsWith(sourceRoot)) {
            try {
                try (java.util.stream.Stream<Path> paths = Files.walk(sourceRoot)) {
                    paths.filter(path -> path.toString().endsWith(".java"))
                            .sorted()
                            .forEach(path -> command.add(path.toString()));
                }
            } catch (IOException ex) {
                publisher.accept("ソース一覧を取得できませんでした: " + ex.getMessage());
                return;
            }
        } else {
            command.add(source.toString());
        }

        try {
            Files.createDirectories(outputDir);
            int compileExit = runProcess(command, publisher);
            if (compileExit != 0) {
                publisher.accept("コンパイルに失敗しました。");
                return;
            }

            String className = classNameFor(source);
            publisher.accept("クラスを実行します: " + className);
            runProcess(List.of("java", "-cp", outputDir.toString(), className), publisher);
        } catch (IOException ex) {
            publisher.accept("実行できませんでした: " + ex.getMessage());
        }
    }

    private int runProcess(List<String> command, Consumer<String> publisher) throws IOException {
        publisher.accept("コマンド: " + String.join(" ", command));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                publisher.accept(line);
            }
        }
        try {
            return process.waitFor();
        } catch (InterruptedException ex) {
            process.destroy();
            Thread.currentThread().interrupt();
            return -1;
        }
    }

    private static String classNameFor(Path source) throws IOException {
        String text = Files.readString(source, StandardCharsets.UTF_8);
        Matcher packageMatcher = PACKAGE_PATTERN.matcher(text);
        String packageName = packageMatcher.find() ? packageMatcher.group(1) : "";
        String simpleName = source.getFileName().toString().replaceFirst("\\.java$", "");
        return packageName.isEmpty() ? simpleName : packageName + "." + simpleName;
    }

    private void appendOutput(String text) {
        outputText.append(text);
        outputText.append(System.lineSeparator());
        outputText.setCaretPosition(outputText.getDocument().getLength());
    }

    private static String readText(Path path) {
        try {
            if (Files.size(path) > TEXT_FILE_LIMIT) {
                return "このファイルは大きすぎて、文字として開けません。";
            }
            String text = Files.readString(path, StandardCharsets.UTF_8);
            if (text.indexOf('\0') >= 0) {
                return "このファイルは文字として開けません。";
            }
            return text;
        } catch (IOException ex) {
            return "このファイルは文字として開けません。";
        }
    }

    private void applyAppIcon() {
        Path iconPath = projectRoot().resolve("app-icon.png");
        try {
            BufferedImage source = ImageIO.read(iconPath.toFile());
            if (source == null) {
                return;
            }
            List<Image> icons = new ArrayList<>();
            for (int size : new int[] {16, 32, 48, 64, 128, 256}) {
                icons.add(scaleIcon(source, size));
            }
            setIconImages(icons);
        } catch (IOException ex) {
            // 画像が読めないときは、ウィンドウの標準アイコンのままにする
        }
    }

    private static BufferedImage scaleIcon(BufferedImage source, int size) {
        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.drawImage(source, 0, 0, size, size, null);
        graphics.dispose();
        return scaled;
    }

    private static Path projectRoot() {
        Path root = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        if (root.getFileName() != null && ".vscode".equals(root.getFileName().toString())) {
            return root.getParent();
        }
        return root;
    }

    private static JPanel messagePage(String message, int fontSize) {
        JTextField field = new JTextField(message);
        field.setColumns(Math.max(message.length(), 8));
        field.setHorizontalAlignment(JTextField.CENTER);
        field.setFont(new Font("Dialog", Font.PLAIN, fontSize));

        JPanel page = new JPanel(new GridBagLayout());
        page.add(field);
        return page;
    }

    private static JButton arrowButton(String arrow, String tip) {
        JButton button = new JButton(arrow);
        button.setFont(new Font("Dialog", Font.PLAIN, 28));
        button.setToolTipText(tip);
        button.setFocusable(false);
        return button;
    }

    private static JPanel centerArrow(JButton button) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        panel.add(button);
        return panel;
    }

    private static final class FileNode extends DefaultMutableTreeNode {
        private final Path path;
        private boolean childrenLoaded;

        private FileNode(Path path) {
            super(nameOf(path));
            this.path = path;
            if (Files.isDirectory(path)) {
                add(new DefaultMutableTreeNode());
            }
        }

        private void loadChildren() {
            if (childrenLoaded || !Files.isDirectory(path)) {
                return;
            }
            removeAllChildren();
            List<Path> children = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(path)) {
                for (Path child : stream) {
                    children.add(child);
                }
            } catch (IOException ex) {
                add(new DefaultMutableTreeNode("開けません"));
                childrenLoaded = true;
                return;
            }
            children.sort(Comparator
                    .comparing((Path child) -> !Files.isDirectory(child))
                    .thenComparing(child -> child.getFileName().toString(), String.CASE_INSENSITIVE_ORDER));
            for (Path child : children) {
                add(new FileNode(child));
            }
            childrenLoaded = true;
        }

        private static String nameOf(Path path) {
            Path name = path.getFileName();
            return name == null ? path.toString() : name.toString();
        }
    }
}


class EcoStudio extends JFrame {
    static final Color BACK = new Color(19, 24, 33);
    static final Color PANEL = new Color(28, 35, 47);
    static final Color TEXT = new Color(224, 232, 240);
    static final Color MUTED = new Color(147, 164, 183);
    static final Color GREEN = new Color(79, 211, 146);
    static final Color RED = new Color(255, 112, 104);
    static final Color BLUE = new Color(94, 174, 255);
    static final Color GOLD = new Color(255, 196, 99);
    final World world = new World();
    final MapView map = new MapView();
    final Chart chart = new Chart();
    final JLabel clock = label("Tick 0");
    final JLabel population = label("");
    final JLabel food = label("");
    final JLabel details = label("個体をクリックして観察");
    final JButton pause = button("一時停止");
    final JSlider speed = new JSlider(1, 12, 4);
    final JSlider growth = new JSlider(0, 100, 38);
    final JSlider mutation = new JSlider(0, 50, 12);
    final JCheckBox trails = new JCheckBox("移動の軌跡");
    final JCheckBox grid = new JCheckBox("グリッド");
    final JCheckBox vision = new JCheckBox("視野を表示");
    final JTextArea log = new JTextArea(7, 25);
    final JComboBox<String> scenario = new JComboBox<>(new String[] {
            "標準", "豊かな草原", "乾燥地帯", "捕食者の増加"
    });
    final JComboBox<String> brush = new JComboBox<>(new String[] {
            "個体を観察", "餌を追加", "草食者を追加", "捕食者を追加", "個体を除去"
    });
    final JLabel brushHint = label("クリックで個体を選択します");
    final ArrayDeque<String> events = new ArrayDeque<>();
    final JComboBox<String> spawnSpecies = new JComboBox<>(new String[] {"草食者", "捕食者"});
    final JTextField spawnAmount = new JTextField("10", 6);
    final JLabel spawnStatus = label("数字を入力して Enter");
    final JCheckBox heatmap = new JCheckBox("個体密度マップ");
    final JCheckBox extinctionPause = new JCheckBox("片方の種が絶滅したら停止");
    boolean hadHerbivores = true;
    boolean hadPredators = true;
    final javax.swing.Timer timer;
    boolean running = true;
    int selected = -1;

    public EcoStudio() {
        super("Eco Studio | 生態系シミュレーター");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(900, 600));
        setSize(1280, 820);
        getContentPane().setBackground(BACK);
        setLayout(new BorderLayout(10, 10));
        add(header(), BorderLayout.NORTH);
        JPanel center = panel(new BorderLayout(8, 8));
        center.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
        center.add(map, BorderLayout.CENTER);
        center.add(chart, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);
        add(sidebar(), BorderLayout.EAST);
        add(footer(), BorderLayout.SOUTH);
        timer = new javax.swing.Timer(80, e -> tick());
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) { timer.stop(); }
        });
        timer.start();
        installKeys();
        event("シミュレーションを開始しました");
        refresh();
        setLocationRelativeTo(null);
    }

    static JLabel label(String text) {
        JLabel result = new JLabel(text);
        result.setForeground(TEXT);
        result.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        return result;
    }

    static JPanel panel(LayoutManager layout) {
        JPanel result = new JPanel(layout);
        result.setBackground(PANEL);
        return result;
    }

    static JButton button(String text) {
        JButton result = new JButton(text);
        result.setBackground(new Color(46, 59, 76));
        result.setForeground(TEXT);
        result.setFocusPainted(false);
        result.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(65, 80, 98)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        return result;
    }

    static void styleCheck(JCheckBox box, boolean checked) {
        box.setOpaque(false);
        box.setForeground(TEXT);
        box.setSelected(checked);
        box.setFocusPainted(false);
    }

    static JPanel section(String title) {
        JPanel result = panel(new BorderLayout(8, 8));
        result.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(51, 62, 78)),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));
        JLabel heading = label(title);
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 15f));
        heading.setForeground(BLUE);
        result.add(heading, BorderLayout.NORTH);
        return result;
    }

    JPanel header() {
        JPanel bar = panel(new BorderLayout(12, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));
        JLabel title = label("ECO STUDIO");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        title.setForeground(GREEN);
        bar.add(title, BorderLayout.WEST);
        JPanel actions = panel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        pause.addActionListener(e -> toggle());
        actions.add(pause);
        JButton step = button("1ステップ");
        step.addActionListener(e -> {
            if (running) toggle();
            world.step();
            refresh();
        });
        actions.add(step);
        JButton reset = button("リセット");
        reset.addActionListener(e -> reset());
        actions.add(reset);
        JButton save = button("保存");
        save.addActionListener(e -> saveWorld());
        actions.add(save);
        JButton load = button("読込");
        load.addActionListener(e -> loadWorld());
        actions.add(load);
        JButton export = button("CSV出力");
        export.addActionListener(e -> exportCsv());
        actions.add(export);
        JButton analysis = button("分析");
        analysis.addActionListener(e -> openAnalysis());
        actions.add(analysis);
        bar.add(actions, BorderLayout.EAST);
        return bar;
    }

    JPanel sidebar() {
        JPanel outer = panel(new BorderLayout());
        outer.setPreferredSize(new Dimension(290, 0));
        outer.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        JPanel stack = panel(new GridLayout(0, 1, 0, 10));
        JPanel stats = section("環境統計");
        JPanel statsBody = panel(new GridLayout(0, 1, 0, 6));
        statsBody.add(clock);
        statsBody.add(population);
        statsBody.add(food);
        stats.add(statsBody);
        stack.add(stats);
        JPanel controls = section("シミュレーション設定");
        JPanel sliders = panel(new GridLayout(0, 1, 0, 4));
        addSlider(sliders, "速度", speed);
        addSlider(sliders, "餌の発生率", growth);
        addSlider(sliders, "突然変異率", mutation);
        controls.add(sliders);
        stack.add(controls);
        JPanel tools = section("環境ツール");
        JPanel toolBody = panel(new GridLayout(0, 1, 0, 6));
        toolBody.add(label("環境プリセット"));
        toolBody.add(scenario);
        JButton apply = button("設定を適用して再開");
        apply.addActionListener(e -> applyScenario());
        toolBody.add(apply);
        toolBody.add(label("マップ操作"));
        toolBody.add(brush);
        brushHint.setFont(brushHint.getFont().deriveFont(12f));
        toolBody.add(brushHint);
        brush.addActionListener(e -> updateBrushHint());
        tools.add(toolBody);
        stack.add(tools);
        JPanel spawning = section("個体の一括追加");
        JPanel spawnBody = panel(new GridLayout(0, 1, 0, 5));
        spawnBody.add(label("種類"));
        spawnBody.add(spawnSpecies);
        spawnBody.add(label("追加する数"));
        spawnBody.add(spawnAmount);
        spawnAmount.addActionListener(e -> spawnAgents());
        JButton spawnButton = button("入力した数を追加");
        spawnButton.addActionListener(e -> spawnAgents());
        spawnBody.add(spawnButton);
        spawnBody.add(spawnStatus);
        spawning.add(spawnBody);
        stack.add(spawning);
        styleCheck(heatmap, false);
        styleCheck(extinctionPause, false);
        heatmap.addActionListener(e -> map.repaint());
        JPanel display = section("表示設定");
        JPanel checks = panel(new GridLayout(0, 1));
        checks.add(heatmap);
        checks.add(extinctionPause);
        styleCheck(trails, false);
        styleCheck(grid, true);
        styleCheck(vision, false);
        checks.add(trails);
        checks.add(grid);
        checks.add(vision);
        display.add(checks);
        stack.add(display);
        JPanel inspector = section("個体インスペクター");
        details.setVerticalAlignment(SwingConstants.TOP);
        inspector.add(details);
        stack.add(inspector);
        JPanel journal = section("イベントログ");
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        log.setBackground(BACK);
        log.setForeground(TEXT);
        log.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        journal.add(new JScrollPane(log));
        stack.add(journal);
        JScrollPane scroll = new JScrollPane(stack);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        outer.add(scroll);
        return outer;
    }

    void addSlider(JPanel parent, String name, JSlider slider) {
        JLabel caption = label(name + "  " + slider.getValue());
        slider.setOpaque(false);
        slider.setForeground(BLUE);
        slider.addChangeListener(e -> caption.setText(name + "  " + slider.getValue()));
        parent.add(caption);
        parent.add(slider);
    }

    JPanel footer() {
        JPanel bottom = panel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(5, 14, 8, 14));
        bottom.add(label("Space: 停止/再開   N: 1ステップ   R: リセット   B: 個体追加の数を入力   Enter: 追加"), BorderLayout.WEST);
        return bottom;
    }

    void installKeys() {
        shortcut("SPACE", "pause", this::toggle);
        shortcut("N", "step", () -> {
            if (running) toggle();
            world.step();
            refresh();
        });
        shortcut("R", "reset", this::reset);
        shortcut("B", "spawn", () -> {
            spawnAmount.scrollRectToVisible(new Rectangle(spawnAmount.getSize()));
            spawnAmount.requestFocusInWindow();
            spawnAmount.selectAll();
        });
    }

    void shortcut(String key, String name, Runnable action) {
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(key), name);
        getRootPane().getActionMap().put(name, new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    void toggle() {
        running = !running;
        pause.setText(running ? "一時停止" : "再開");
    }

    void reset() {
        world.reset(System.nanoTime());
        selected = -1;
        hadHerbivores = world.count(false) > 0;
        hadPredators = world.count(true) > 0;
        event("環境をリセットしました");
        chart.repaint();
        refresh();
    }

    void tick() {
        if (!running) return;
        world.growth = growth.getValue() / 100.0;
        world.mutation = mutation.getValue() / 100.0;
        for (int i = 0; i < speed.getValue(); i++) {
            world.step();
        }
        boolean herb = world.count(false) > 0;
        boolean pred = world.count(true) > 0;
        if ((hadHerbivores && !herb) || (hadPredators && !pred)) {
            event("個体群が絶滅しました");
            if (extinctionPause.isSelected() && running) toggle();
        }
        hadHerbivores = herb;
        hadPredators = pred;
        refresh();
    }

    void spawnAgents() {
        int amount;
        try {
            amount = Integer.parseInt(spawnAmount.getText().trim());
        } catch (NumberFormatException ex) {
            spawnStatus.setText("整数を入力してください");
            return;
        }
        if (amount < 1 || amount > World.MAX_AGENTS) {
            spawnStatus.setText("1〜" + World.MAX_AGENTS + " を入力");
            return;
        }
        int room = World.MAX_AGENTS - world.agents.size();
        int added = Math.min(amount, Math.max(0, room));
        boolean predator = spawnSpecies.getSelectedIndex() == 1;
        for (int i = 0; i < added; i++) world.addAgent(predator);
        hadHerbivores = world.count(false) > 0;
        hadPredators = world.count(true) > 0;
        spawnStatus.setText(added + " 体追加 / 空き " + (room - added));
        event((predator ? "捕食者" : "草食者") + "を " + added + " 体追加");
        refresh();
    }

    void refresh() {
        int herb = world.count(false);
        int pred = world.count(true);
        clock.setText("Tick  " + world.tick);
        population.setText("<html><font color='#4fd392'>草食 " + herb
                + "</font>　<font color='#ff7068'>捕食 " + pred + "</font></html>");
        food.setText("餌  " + world.foodCount());
        Agent a = world.find(selected);
        if (a == null) {
            selected = -1;
            details.setText("<html>個体をクリックして観察</html>");
        } else {
            details.setText("<html>ID " + a.id + "<br>"
                    + (a.predator ? "捕食者" : "草食者")
                    + "<br>年齢 " + a.age + "<br>繁殖 "
                    + (world.readyToBreed(a) ? "可能" : "条件待ち")
                    + "<br>次の繁殖まで " + Math.max(0, 180 - (world.tick - a.lastBirthTick))
                    + "<br>エネルギー "
                    + String.format(Locale.ROOT, "%.1f", a.energy)
                    + "<br>速度 " + String.format(Locale.ROOT, "%.2f", a.speed)
                    + "<br>視野 " + String.format(Locale.ROOT, "%.1f", a.sight) + "</html>");
        }
        map.repaint();
        chart.repaint();
    }

    void saveWorld() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Eco snapshot", "eco"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.toString().endsWith(".eco")) path = Paths.get(path + ".eco");
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                "上書きしますか？", "保存", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try {
            world.save(path);
        } catch (IOException ex) {
            error(ex);
        }
    }

    void loadWorld() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Eco snapshot", "eco"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            world.load(chooser.getSelectedFile().toPath());
            selected = -1;
            growth.setValue((int) Math.round(world.growth * 100));
            mutation.setValue((int) Math.round(world.mutation * 100));
            event("保存データを読み込みました");
            refresh();
        } catch (IOException | ClassNotFoundException | RuntimeException ex) {
            error(ex);
        }
    }

    void error(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "ファイル操作",
                JOptionPane.ERROR_MESSAGE);
    }

    void event(String message) {
        events.addLast("[" + world.tick + "] " + message);
        while (events.size() > 40) events.removeFirst();
        log.setText(String.join("\n", events));
        log.setCaretPosition(log.getDocument().getLength());
    }

    void updateBrushHint() {
        String[] hints = {
                "クリックで個体を選択します",
                "クリックした地点に餌を置きます",
                "クリックした地点に草食者を置きます",
                "クリックした地点に捕食者を置きます",
                "近くの個体を取り除きます"
        };
        brushHint.setText(hints[brush.getSelectedIndex()]);
    }

    void applyScenario() {
        int choice = scenario.getSelectedIndex();
        int[] growthRates = {38, 85, 12, 48};
        int[] mutationRates = {12, 10, 20, 15};
        growth.setValue(growthRates[choice]);
        mutation.setValue(mutationRates[choice]);
        world.growth = growth.getValue() / 100.0;
        world.mutation = mutation.getValue() / 100.0;
        world.reset(System.nanoTime());
        if (choice == 1) {
            for (int i = 0; i < 100; i++) world.addFood();
            for (int i = 0; i < 15; i++) world.addAgent(false);
        } else if (choice == 2) {
            while (world.pellets.size() > 30) {
                world.pellets.remove(world.pellets.size() - 1);
            }
            world.agents.removeIf(a -> a.predator);
            for (int i = 0; i < 3; i++) world.addAgent(true);
        } else if (choice == 3) {
            for (int i = 0; i < 14; i++) world.addAgent(true);
        }
        world.samples.clear();
        world.record();
        selected = -1;
        event("環境を変更: " + scenario.getSelectedItem());
        refresh();
    }

    void useBrush(double x, double y) {
        if (x < 0 || y < 0 || x >= World.W || y >= World.H) return;
        int mode = brush.getSelectedIndex();
        if (mode == 1) {
            if (world.pellets.size() >= World.MAX_FOOD) {
                event("餌の上限に達しました");
                return;
            }
            world.pellets.add(new Pellet(x, y));
            event("餌を追加しました");
        } else if (mode == 2 || mode == 3) {
            if (world.agents.size() >= World.MAX_AGENTS) {
                event("個体の上限に達しました");
                return;
            }
            Agent a = new Agent(world.nextId++, mode == 3, x, y, world.rng);
            world.agents.add(a);
            selected = a.id;
            event("個体を追加: ID " + a.id);
        } else if (mode == 4) {
            Agent nearest = null;
            double best = 24;
            for (Agent a : world.agents) {
                double distance = a.distance(x, y);
                if (distance < best) {
                    best = distance;
                    nearest = a;
                }
            }
            if (nearest != null) {
                world.agents.remove(nearest);
                if (selected == nearest.id) selected = -1;
                event("個体を除去: ID " + nearest.id);
            }
        }
        refresh();
    }

    void exportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CSV", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = Paths.get(path + ".csv");
        }
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                "上書きしますか？", "CSV出力", JOptionPane.YES_NO_OPTION)
                != JOptionPane.YES_OPTION) return;
        try (BufferedWriter writer = Files.newBufferedWriter(path)) {
            writer.write("tick,herbivores,predators,food");
            writer.newLine();
            for (Sample sample : world.samples) {
                writer.write(sample.tick + "," + sample.herb + ","
                        + sample.pred + "," + sample.food);
                writer.newLine();
            }
            event("CSVを出力しました");
        } catch (IOException ex) {
            error(ex);
        }
    }

    void openAnalysis() {
        JDialog dialog = new JDialog(this, "個体群の分析", false);
        AnalysisView view = new AnalysisView();
        dialog.add(view);
        dialog.setSize(620, 460);
        dialog.setLocationRelativeTo(this);
        javax.swing.Timer update = new javax.swing.Timer(500, e -> view.repaint());
        dialog.addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                update.stop();
            }
        });
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        update.start();
        dialog.setVisible(true);
    }

    static class Metrics {
        int count;
        double energy;
        double speed;
        double sight;
        double age;
        double maxAge;
        final int[] energyBins = new int[10];

        void include(Agent agent) {
            count++;
            energy += agent.energy;
            speed += agent.speed;
            sight += agent.sight;
            age += agent.age;
            maxAge = Math.max(maxAge, agent.age);
            int bin = (int) (agent.energy / 25);
            bin = Math.max(0, Math.min(energyBins.length - 1, bin));
            energyBins[bin]++;
        }

        double mean(double sum) {
            return count == 0 ? 0 : sum / count;
        }
    }

    class AnalysisView extends JPanel {
        AnalysisView() {
            setBackground(PANEL);
        }

        Metrics measure(boolean predator) {
            Metrics result = new Metrics();
            for (Agent agent : world.agents) {
                if (agent.predator == predator) result.include(agent);
            }
            return result;
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            Metrics herb = measure(false);
            Metrics pred = measure(true);
            g.setColor(TEXT);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            g.drawString("個体群レポート", 22, 34);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            g.setColor(MUTED);
            g.drawString("Tick " + world.tick, 22, 54);
            int half = getWidth() / 2;
            drawMetrics(g, herb, "草食者", GREEN, 22, 88);
            drawMetrics(g, pred, "捕食者", RED, half + 12, 88);
            int chartTop = 225;
            int chartHeight = Math.max(20, getHeight() - chartTop - 44);
            int chartWidth = Math.max(20, getWidth() - 64);
            int max = 1;
            for (int i = 0; i < 10; i++) {
                max = Math.max(max, Math.max(herb.energyBins[i], pred.energyBins[i]));
            }
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
            g.setColor(TEXT);
            g.drawString("エネルギー分布", 22, chartTop - 12);
            double slot = chartWidth / 10.0;
            for (int i = 0; i <= 4; i++) {
                int y = chartTop + chartHeight - chartHeight * i / 4;
                g.setColor(new Color(57, 68, 83));
                g.drawLine(32, y, 32 + chartWidth, y);
                g.setColor(MUTED);
                g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 10));
                g.drawString(Integer.toString(max * i / 4), 8, y + 4);
            }
            for (int i = 0; i < 10; i++) {
                int x = 32 + (int) (slot * i);
                int bar = Math.max(2, (int) (slot * 0.34));
                int h1 = chartHeight * herb.energyBins[i] / max;
                int h2 = chartHeight * pred.energyBins[i] / max;
                g.setColor(GREEN);
                g.fillRect(x + 2, chartTop + chartHeight - h1, bar, h1);
                g.setColor(RED);
                g.fillRect(x + bar + 4, chartTop + chartHeight - h2, bar, h2);
                g.setColor(MUTED);
                g.drawString(Integer.toString(i * 25), x + 2, chartTop + chartHeight + 16);
            }
            g.dispose();
        }

        void drawMetrics(Graphics2D g, Metrics m, String title, Color color, int x, int y) {
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            g.setColor(color);
            g.drawString(title + "  " + m.count, x, y);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            g.setColor(TEXT);
            String[] rows = {
                    "平均エネルギー " + format(m.mean(m.energy)),
                    "平均速度       " + format(m.mean(m.speed)),
                    "平均視野       " + format(m.mean(m.sight)),
                    "平均年齢       " + format(m.mean(m.age)),
                    "最高年齢       " + format(m.maxAge)
            };
            for (int i = 0; i < rows.length; i++) {
                g.drawString(rows[i], x, y + 22 + 19 * i);
            }
        }

        String format(double value) {
            return String.format(Locale.ROOT, "%.1f", value);
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new EcoStudio().setVisible(true));
    }

    static class Agent implements Serializable {
        private static final long serialVersionUID = 1L;
        int id;
        boolean predator;
        double x, y, vx, vy, energy, speed, sight;
        int age;
        int lastBirthTick = -1000;
        final ArrayDeque<Point2D.Double> history = new ArrayDeque<>();

        Agent(int id, boolean predator, double x, double y, Random rng) {
            this.id = id;
            this.predator = predator;
            this.x = x;
            this.y = y;
            speed = (predator ? 1.8 : 1.35) * (0.8 + rng.nextDouble() * 0.4);
            sight = (predator ? 85 : 65) * (0.8 + rng.nextDouble() * 0.4);
            energy = predator ? 85 : 65;
            double angle = rng.nextDouble() * Math.PI * 2;
            vx = Math.cos(angle) * speed;
            vy = Math.sin(angle) * speed;
        }

        void inherit(Agent parent, double mutation, Random rng) {
            speed = clamp(parent.speed * (1 + rng.nextGaussian() * mutation), 0.6, 3.5);
            sight = clamp(parent.sight * (1 + rng.nextGaussian() * mutation), 20, 150);
        }

        double distance(double px, double py) {
            return Math.hypot(x - px, y - py);
        }

        void steer(double dx, double dy, boolean flee) {
            double length = Math.hypot(dx, dy);
            if (length < 0.01) return;
            double sign = flee ? -1 : 1;
            vx = vx * 0.68 + sign * dx / length * speed * 0.32;
            vy = vy * 0.68 + sign * dy / length * speed * 0.32;
        }

        void move(Random rng) {
            age++;
            vx += rng.nextGaussian() * 0.22;
            vy += rng.nextGaussian() * 0.22;
            double length = Math.hypot(vx, vy);
            if (length > speed) {
                vx *= speed / length;
                vy *= speed / length;
            }
            x += vx;
            y += vy;
            if (x < 0 || x >= World.W) {
                vx = -vx;
                x = clamp(x, 0, World.W - 0.01);
            }
            if (y < 0 || y >= World.H) {
                vy = -vy;
                y = clamp(y, 0, World.H - 0.01);
            }
            history.addLast(new Point2D.Double(x, y));
            while (history.size() > 16) history.removeFirst();
            energy -= 0.035 + speed * speed * 0.012;
            if (predator) energy -= 0.025;
        }

        static double clamp(double n, double lo, double hi) {
            return Math.max(lo, Math.min(hi, n));
        }
    }

    static class Pellet implements Serializable {
        private static final long serialVersionUID = 1L;
        double x, y;
        Pellet(double x, double y) {
            this.x = x;
            this.y = y;
        }
    }

    static class Sample implements Serializable {
        private static final long serialVersionUID = 1L;
        int tick, herb, pred, food;
        Sample(int tick, int herb, int pred, int food) {
            this.tick = tick;
            this.herb = herb;
            this.pred = pred;
            this.food = food;
        }
    }

    static class World implements Serializable {
        private static final long serialVersionUID = 1L;
        static final int W = 900;
        static final int H = 540;
        static final int MAX_AGENTS = 220;
        static final int MAX_FOOD = 420;
        ArrayList<Agent> agents = new ArrayList<>();
        ArrayList<Pellet> pellets = new ArrayList<>();
        ArrayDeque<Sample> samples = new ArrayDeque<>();
        Random rng = new Random();
        int tick, nextId;
        double growth = 0.38;
        double mutation = 0.12;

        World() {
            reset(System.nanoTime());
        }

        void reset(long seed) {
            rng = new Random(seed);
            agents.clear();
            pellets.clear();
            samples.clear();
            tick = 0;
            nextId = 0;
            for (int i = 0; i < 85; i++) addFood();
            for (int i = 0; i < 36; i++) addAgent(false);
            for (int i = 0; i < 7; i++) addAgent(true);
            record();
        }

        void addFood() {
            if (pellets.size() >= MAX_FOOD) return;
            pellets.add(new Pellet(rng.nextDouble() * W, rng.nextDouble() * H));
        }

        void addAgent(boolean predator) {
            if (agents.size() >= MAX_AGENTS) return;
            agents.add(new Agent(nextId++, predator,
                    rng.nextDouble() * W, rng.nextDouble() * H, rng));
        }

        int count(boolean predator) {
            int n = 0;
            for (Agent a : agents) if (a.predator == predator) n++;
            return n;
        }

        int foodCount() {
            return pellets.size();
        }

        Agent find(int id) {
            for (Agent a : agents) if (a.id == id) return a;
            return null;
        }

        void record() {
            samples.addLast(new Sample(tick, count(false), count(true), foodCount()));
            while (samples.size() > 180) samples.removeFirst();
        }

        void step() {
            tick++;
            if (rng.nextDouble() < growth) addFood();
            if (rng.nextDouble() < growth * 0.6) addFood();
            HashSet<Integer> dead = new HashSet<>();
            for (Agent a : agents) {
                if (dead.contains(a.id)) continue;
                steerAgent(a, dead);
                a.move(rng);
                if (a.predator) eatPrey(a, dead);
                else eatFood(a);
                if (a.energy <= 0 || a.age > (a.predator ? 2600 : 1800)) {
                    dead.add(a.id);
                }
            }
            agents.removeIf(a -> dead.contains(a.id));
            ArrayList<Agent> births = reproduce();
            agents.addAll(births);
            if (tick % 8 == 0) record();
        }

        boolean readyToBreed(Agent a) {
            double requiredEnergy = a.predator ? 120 : 90;
            return a.age >= 60 && a.energy >= requiredEnergy
                    && tick - a.lastBirthTick >= 180;
        }

        ArrayList<Agent> reproduce() {
            ArrayList<Agent> births = new ArrayList<>();
            HashSet<Integer> paired = new HashSet<>();
            for (Agent parent : agents) {
                if (agents.size() + births.size() >= MAX_AGENTS) break;
                if (paired.contains(parent.id) || !readyToBreed(parent)) continue;
                Agent mate = null;
                double nearest = 18;
                for (Agent candidate : agents) {
                    if (candidate == parent || candidate.predator != parent.predator
                            || paired.contains(candidate.id) || !readyToBreed(candidate)) continue;
                    double distance = parent.distance(candidate.x, candidate.y);
                    if (distance <= nearest) {
                        nearest = distance;
                        mate = candidate;
                    }
                }
                if (mate == null) continue;
                Agent child = new Agent(nextId++, parent.predator,
                        Agent.clamp((parent.x + mate.x) / 2 + rng.nextGaussian() * 4, 0, W - 1),
                        Agent.clamp((parent.y + mate.y) / 2 + rng.nextGaussian() * 4, 0, H - 1), rng);
                double speedGene = (parent.speed + mate.speed) / 2;
                double sightGene = (parent.sight + mate.sight) / 2;
                child.speed = Agent.clamp(speedGene * (1 + rng.nextGaussian() * mutation), 0.6, 3.5);
                child.sight = Agent.clamp(sightGene * (1 + rng.nextGaussian() * mutation), 20, 150);
                parent.energy -= 25;
                mate.energy -= 25;
                child.energy = 40;
                parent.lastBirthTick = tick;
                mate.lastBirthTick = tick;
                child.lastBirthTick = tick;
                paired.add(parent.id);
                paired.add(mate.id);
                births.add(child);
            }
            return births;
        }

        Agent findMate(Agent agent, Set<Integer> dead) {
            if (!readyToBreed(agent)) return null;
            Agent result = null;
            double nearest = agent.sight;
            for (Agent candidate : agents) {
                if (candidate == agent || candidate.predator != agent.predator
                        || dead.contains(candidate.id) || !readyToBreed(candidate)) continue;
                double distance = agent.distance(candidate.x, candidate.y);
                if (distance < nearest) {
                    nearest = distance;
                    result = candidate;
                }
            }
            return result;
        }

        void steerAgent(Agent a, Set<Integer> dead) {
            Agent target = null;
            double best = a.sight;
            for (Agent b : agents) {
                if (a == b || b.predator == a.predator || dead.contains(b.id)) continue;
                double d = a.distance(b.x, b.y);
                if (d < best) {
                    best = d;
                    target = b;
                }
            }
            if (target != null) {
                a.steer(target.x - a.x, target.y - a.y, !a.predator);
                return;
            }
            Agent mate = findMate(a, dead);
            if (mate != null) {
                a.steer(mate.x - a.x, mate.y - a.y, false);
                return;
            }
            if (a.predator) return;
            Pellet nearest = null;
            best = a.sight;
            for (Pellet p : pellets) {
                double d = a.distance(p.x, p.y);
                if (d < best) {
                    best = d;
                    nearest = p;
                }
            }
            if (nearest != null) a.steer(nearest.x - a.x, nearest.y - a.y, false);
        }

        void eatFood(Agent a) {
            for (int i = pellets.size() - 1; i >= 0; i--) {
                Pellet p = pellets.get(i);
                if (a.distance(p.x, p.y) < 8) {
                    pellets.remove(i);
                    a.energy = Math.min(180, a.energy + 19);
                    return;
                }
            }
        }

        void eatPrey(Agent a, Set<Integer> dead) {
            for (Agent b : agents) {
                if (b.predator || dead.contains(b.id)) continue;
                if (a.distance(b.x, b.y) < 11) {
                    dead.add(b.id);
                    a.energy = Math.min(230, a.energy + 50);
                    return;
                }
            }
        }

        void save(Path path) throws IOException {
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(path))) {
                out.writeObject(this);
            }
        }

        void load(Path path) throws IOException, ClassNotFoundException {
            World other;
            try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(path))) {
                in.setObjectInputFilter(info -> {
                    if (info.depth() > 30 || info.references() > 100000
                            || info.arrayLength() > 100000) return ObjectInputFilter.Status.REJECTED;
                    Class<?> c = info.serialClass();
                    if (c == null) return ObjectInputFilter.Status.UNDECIDED;
                    if (c.isArray()) c = c.getComponentType();
                    String n = c.getName();
                    if (c.isPrimitive() || n.startsWith("EcoStudio$")
                            || n.startsWith("java.util.") || n.startsWith("java.lang.")
                            || n.equals("java.awt.geom.Point2D$Double")) {
                        return ObjectInputFilter.Status.ALLOWED;
                    }
                    return ObjectInputFilter.Status.REJECTED;
                });
                Object value = in.readObject();
                if (!(value instanceof World)) throw new IOException("無効な保存形式です");
                other = (World) value;
            }
            if (other.agents.size() > MAX_AGENTS || other.pellets.size() > MAX_FOOD) {
                throw new IOException("保存データの個体数が上限を超えています");
            }
            agents = other.agents;
            pellets = other.pellets;
            samples = other.samples;
            rng = other.rng;
            tick = other.tick;
            nextId = other.nextId;
            growth = other.growth;
            mutation = other.mutation;
        }
    }

    class MapView extends JPanel {
        double scale = 1;
        double ox, oy;

        MapView() {
            setBackground(BACK);
            setPreferredSize(new Dimension(800, 480));
            addMouseListener(new MouseAdapter() {
                public void mousePressed(MouseEvent e) {
                    double x = (e.getX() - ox) / scale;
                    double y = (e.getY() - oy) / scale;
                    if (brush.getSelectedIndex() != 0) {
                        useBrush(x, y);
                        return;
                    }
                    Agent nearest = null;
                    double best = 24 / scale;
                    for (Agent a : world.agents) {
                        double d = a.distance(x, y);
                        if (d < best) {
                            nearest = a;
                            best = d;
                        }
                    }
                    selected = nearest == null ? -1 : nearest.id;
                    refresh();
                }
            });
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            scale = Math.max(0.01, Math.min(getWidth() / (double) World.W,
                    getHeight() / (double) World.H));
            ox = (getWidth() - World.W * scale) / 2;
            oy = (getHeight() - World.H * scale) / 2;
            g.translate(ox, oy);
            g.scale(scale, scale);
            g.clip(new Rectangle2D.Double(0, 0, World.W, World.H));
            g.setPaint(new GradientPaint(0, 0, new Color(25, 47, 48),
                    World.W, World.H, new Color(22, 33, 44)));
            g.fillRect(0, 0, World.W, World.H);
            if (grid.isSelected()) drawGrid(g);
            if (heatmap.isSelected()) drawHeatmap(g);
            drawFood(g);
            for (Agent a : world.agents) drawAgent(g, a);
            g.dispose();
        }

        void drawGrid(Graphics2D g) {
            g.setColor(new Color(255, 255, 255, 13));
            g.setStroke(new BasicStroke(1));
            for (int x = 0; x < World.W; x += 30) g.drawLine(x, 0, x, World.H);
            for (int y = 0; y < World.H; y += 30) g.drawLine(0, y, World.W, y);
        }

        void drawHeatmap(Graphics2D g) {
            int cell = 45;
            int columns = (World.W + cell - 1) / cell;
            int rows = (World.H + cell - 1) / cell;
            int[][] herb = new int[rows][columns];
            int[][] pred = new int[rows][columns];
            int peak = 1;
            for (Agent agent : world.agents) {
                int x = Math.max(0, Math.min(columns - 1, (int) (agent.x / cell)));
                int y = Math.max(0, Math.min(rows - 1, (int) (agent.y / cell)));
                if (agent.predator) pred[y][x]++;
                else herb[y][x]++;
                peak = Math.max(peak, herb[y][x] + pred[y][x]);
            }
            for (int y = 0; y < rows; y++) {
                for (int x = 0; x < columns; x++) {
                    int total = herb[y][x] + pred[y][x];
                    if (total == 0) continue;
                    int alpha = 35 + (int) (125.0 * total / peak);
                    int red = (GREEN.getRed() * herb[y][x] + RED.getRed() * pred[y][x]) / total;
                    int green = (GREEN.getGreen() * herb[y][x] + RED.getGreen() * pred[y][x]) / total;
                    int blue = (GREEN.getBlue() * herb[y][x] + RED.getBlue() * pred[y][x]) / total;
                    g.setColor(new Color(red, green, blue, alpha));
                    g.fillRect(x * cell, y * cell, cell, cell);
                }
            }
        }

        void drawFood(Graphics2D g) {
            g.setColor(GOLD);
            for (Pellet p : world.pellets) {
                g.fill(new Ellipse2D.Double(p.x - 2.5, p.y - 2.5, 5, 5));
            }
        }

        void drawAgent(Graphics2D g, Agent a) {
            Color color = a.predator ? RED : GREEN;
            if (trails.isSelected()) drawTrail(g, a, color);
            if (selected == a.id && vision.isSelected()) {
                g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 45));
                g.fill(new Ellipse2D.Double(a.x - a.sight, a.y - a.sight,
                        a.sight * 2, a.sight * 2));
            }
            Graphics2D body = (Graphics2D) g.create();
            body.translate(a.x, a.y);
            body.rotate(Math.atan2(a.vy, a.vx));
            body.setColor(color);
            double size = a.predator ? 7 : 5;
            body.fill(new Ellipse2D.Double(-size * 1.3, -size * 0.8,
                    size * 2.6, size * 1.6));
            body.setColor(BACK);
            body.fill(new Ellipse2D.Double(size * 0.5, -1.5, 3, 3));
            body.dispose();
            if (selected == a.id) {
                g.setColor(TEXT);
                g.setStroke(new BasicStroke(1.5f));
                g.draw(new Ellipse2D.Double(a.x - 12, a.y - 12, 24, 24));
            }
        }

        void drawTrail(Graphics2D g, Agent a, Color color) {
            g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 90));
            g.setStroke(new BasicStroke(1.5f));
            Path2D path = new Path2D.Double();
            boolean first = true;
            for (Point2D p : a.history) {
                if (first) {
                    path.moveTo(p.getX(), p.getY());
                    first = false;
                } else {
                    path.lineTo(p.getX(), p.getY());
                }
            }
            g.draw(path);
        }
    }

    class Chart extends JPanel {
        Chart() {
            setPreferredSize(new Dimension(600, 180));
            setBackground(PANEL);
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            g.setColor(TEXT);
            g.drawString("個体数の推移", 14, 20);
            int left = 46;
            int top = 36;
            int width = Math.max(1, getWidth() - 62);
            int height = Math.max(1, getHeight() - 60);
            int max = 20;
            for (Sample s : world.samples) max = Math.max(max, Math.max(s.herb, s.pred));
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
            for (int i = 0; i <= 4; i++) {
                int y = top + height * i / 4;
                g.setColor(new Color(55, 67, 82));
                g.drawLine(left, y, left + width, y);
                g.setColor(MUTED);
                g.drawString(Integer.toString(max * (4 - i) / 4), 8, y + 4);
            }
            drawSeries(g, left, top, width, height, max, false);
            drawSeries(g, left, top, width, height, max, true);
            g.setColor(GREEN);
            g.drawString("● 草食", getWidth() - 130, 20);
            g.setColor(RED);
            g.drawString("● 捕食", getWidth() - 65, 20);
            g.dispose();
        }

        void drawSeries(Graphics2D g, int x, int y, int w, int h,
                        int max, boolean predator) {
            Path2D line = new Path2D.Double();
            int index = 0;
            int total = world.samples.size();
            for (Sample s : world.samples) {
                double px = x + w * index / (double) Math.max(1, total - 1);
                double py = y + h - h * (predator ? s.pred : s.herb) / (double) max;
                if (index == 0) line.moveTo(px, py);
                else line.lineTo(px, py);
                index++;
            }
            g.setColor(predator ? RED : GREEN);
            g.setStroke(new BasicStroke(2f));
            g.draw(line);
        }
    }
}

