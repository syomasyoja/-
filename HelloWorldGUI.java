import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.event.*;
import javax.swing.filechooser.FileNameExtensionFilter;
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
    final JCheckBox repeatLearning = new JCheckBox("世代を自動で繰り返す", true);
    final JSpinner episodeLength = new JSpinner(new SpinnerNumberModel(1500, 100, 10000, 100));
    int generation = 1;
    final EcoGenerationLog generationLog = new EcoGenerationLog();
    EcoEvolutionDashboard evolutionDashboard;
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
        loadCheckpoint();
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                timer.stop();
                saveCheckpoint();
            }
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
        JButton lab = button("研究ラボ");
        lab.addActionListener(e -> new EcoResearchLab().setVisible(true));
        actions.add(lab);
        JButton brain = button("学習AI");
        brain.addActionListener(e -> new EcoBrainConsole(this).setVisible(true));
        actions.add(brain);
        JButton evolution = button("世代分析");
        evolution.addActionListener(e -> {
            if (evolutionDashboard == null || !evolutionDashboard.isDisplayable()) {
                evolutionDashboard = new EcoEvolutionDashboard(this);
            }
            evolutionDashboard.setVisible(true);
            evolutionDashboard.toFront();
        });
        actions.add(evolution);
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
        JPanel episodes = section("反復学習");
        JPanel episodeBody = panel(new GridLayout(0, 1, 0, 5));
        styleCheck(repeatLearning, false);
        episodeBody.add(repeatLearning);
        episodeBody.add(label("世代の長さ（Tick）"));
        episodeBody.add(episodeLength);
        episodes.add(episodeBody);
        stack.add(episodes);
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
        finishGeneration();
        saveCheckpoint();
        world.reset(System.nanoTime());
        selected = -1;
        hadHerbivores = world.count(false) > 0;
        hadPredators = world.count(true) > 0;
        event("環境をリセットしました");
        chart.repaint();
        refresh();
    }

    void finishGeneration() {
        if (generationLog.samples == 0) return;
        generationLog.finish(generation, world);
        if (evolutionDashboard != null && evolutionDashboard.isDisplayable()) {
            evolutionDashboard.onGeneration();
        }
        generation++;
    }

    Path checkpointPath() {
        Path root = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize();
        if (root.getFileName() != null && ".vscode".equals(root.getFileName().toString())) {
            root = root.getParent();
        }
        return root.resolve("eco-learning.qbrain");
    }

    void saveCheckpoint() {
        saveCheckpoint(false);
    }

    void saveCheckpoint(boolean force) {
        if (!force && world.herbBrain.updates == 0 && world.predBrain.updates == 0) return;
        Path path = checkpointPath();
        Path temporary = null;
        try {
            temporary = Files.createTempFile(path.getParent(), "eco-learning-", ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(temporary)))) {
                out.writeInt(EcoBrainConsole.MAGIC);
                out.writeInt(EcoBrainConsole.VERSION);
                out.writeInt(EcoBrain.STATES);
                out.writeInt(EcoBrain.ACTIONS);
                world.herbBrain.write(out);
                world.predBrain.write(out);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            event("学習結果の自動保存に失敗: " + ex.getMessage());
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            }
        }
    }

    void loadCheckpoint() {
        Path path = checkpointPath();
        if (!Files.isRegularFile(path)) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(path)))) {
            if (in.readInt() != EcoBrainConsole.MAGIC || in.readInt() != EcoBrainConsole.VERSION
                    || in.readInt() != EcoBrain.STATES || in.readInt() != EcoBrain.ACTIONS) {
                throw new IOException("対応していない学習形式です");
            }
            EcoBrain herb = EcoBrain.read(in);
            EcoBrain pred = EcoBrain.read(in);
            world.herbBrain = herb;
            world.predBrain = pred;
            event("前回の学習結果を復元しました");
        } catch (IOException ex) {
            event("学習結果を復元できませんでした: " + ex.getMessage());
        }
    }

    void tick() {
        if (!running) return;
        world.growth = growth.getValue() / 100.0;
        world.mutation = mutation.getValue() / 100.0;
        for (int i = 0; i < speed.getValue(); i++) {
            world.step();
            generationLog.sample(world);
            if (repeatLearning.isSelected()
                    && world.tick >= ((Number) episodeLength.getValue()).intValue()) {
                finishGeneration();
                saveCheckpoint();
                world.reset(System.nanoTime());
                selected = -1;
                hadHerbivores = world.count(false) > 0;
                hadPredators = world.count(true) > 0;
                event("反復学習：第 " + generation + " 世代を開始");
            }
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
        clock.setText("Tick  " + world.tick + "   世代 " + generation);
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
            finishGeneration();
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
        finishGeneration();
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
        boolean learningActionActive;
        int learningState;
        int learningAction;
        int nextDecisionTick;
        double decisionEnergy;
        double decisionPotential;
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
        EcoBrain herbBrain = new EcoBrain();
        EcoBrain predBrain = new EcoBrain();
        boolean learningEnabled = true;
        boolean trainingEnabled = true;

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
                if (learningEnabled) steerWithBrain(a, dead);
                else steerAgent(a, dead);
                a.move(rng);
                if (a.predator) eatPrey(a, dead);
                else eatFood(a);
                if (a.energy <= 0 || a.age > (a.predator ? 2600 : 1800)) {
                    dead.add(a.id);
                }
            }
            for (Agent a : agents) {
                if (dead.contains(a.id)) finishLearning(a);
            }
            agents.removeIf(a -> dead.contains(a.id));
            ArrayList<Agent> births = reproduce();
            agents.addAll(births);
            if (tick % 8 == 0) record();
        }

        EcoBrain brainFor(Agent a) {
            return a.predator ? predBrain : herbBrain;
        }

        void steerWithBrain(Agent a, Set<Integer> dead) {
            EcoBrain brain = brainFor(a);
            if (!a.learningActionActive || tick >= a.nextDecisionTick) {
                EcoBrain.Observation observation = EcoBrain.observe(this, a, dead);
                if (a.learningActionActive && trainingEnabled) {
                    double reward = (a.energy - a.decisionEnergy) / 20.0
                            + 2.0 * (observation.potential - a.decisionPotential) - 0.02;
                    brain.update(a.learningState, a.learningAction, reward, observation.state, false);
                }
                a.learningState = observation.state;
                a.learningAction = brain.choose(observation.state, rng, trainingEnabled);
                a.decisionEnergy = a.energy;
                a.decisionPotential = observation.potential;
                a.learningActionActive = true;
                a.nextDecisionTick = tick + EcoBrain.DECISION_INTERVAL;
            }
            double angle = a.learningAction * Math.PI * 2 / EcoBrain.ACTIONS;
            double desiredX = Math.cos(angle) * a.speed;
            double desiredY = Math.sin(angle) * a.speed;
            a.vx = a.vx * 0.65 + desiredX * 0.35;
            a.vy = a.vy * 0.65 + desiredY * 0.35;
        }

        void finishLearning(Agent a) {
            if (a.learningActionActive && learningEnabled && trainingEnabled) {
                double reward = (a.energy - a.decisionEnergy) / 20.0 - 2.0;
                brainFor(a).update(a.learningState, a.learningAction, reward, 0, true);
            }
            a.learningActionActive = false;
        }

        void clearLearningMemory() {
            for (Agent a : agents) a.learningActionActive = false;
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
                    if (c.isPrimitive() || n.equals("EcoBrain") || n.startsWith("EcoStudio$")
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
            herbBrain = other.herbBrain == null ? new EcoBrain() : other.herbBrain;
            predBrain = other.predBrain == null ? new EcoBrain() : other.predBrain;
            learningEnabled = other.herbBrain == null || other.learningEnabled;
            trainingEnabled = other.herbBrain == null || other.trainingEnabled;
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



class EcoResearchLab extends JFrame {
    static final Color BG = new Color(19, 24, 33);
    static final Color PANEL = new Color(28, 35, 47);
    static final Color TEXT = new Color(224, 232, 240);
    static final Color MUTED = new Color(147, 164, 183);
    static final Color GREEN = new Color(79, 211, 146);
    static final Color RED = new Color(255, 112, 104);
    static final Color BLUE = new Color(94, 174, 255);
    static final Color GOLD = new Color(255, 196, 99);
    final JTabbedPane tabs = new JTabbedPane();
    final ConfigEditor config;
    final ArrayList<Trial> trials = new ArrayList<>();
    final TrialTable tableModel = new TrialTable();
    final JTable table = new JTable(tableModel);
    final Plot plot = new Plot();
    final Replay replay = new Replay();
    final Summary summary = new Summary();
    final JLabel status = new JLabel("実験条件を設定してください");
    final JProgressBar progress = new JProgressBar(0, 100);
    final JButton start = new JButton("実験開始");
    final JButton cancel = new JButton("中止");
    final JButton export = new JButton("CSV出力");
    final JButton clear = new JButton("結果を消去");
    final JCheckBox showFood = new JCheckBox("餌", true);
    final JCheckBox showHerb = new JCheckBox("草食者", true);
    final JCheckBox showPred = new JCheckBox("捕食者", true);
    final JCheckBox normalize = new JCheckBox("割合で表示");
    SwingWorker<List<Trial>, Integer> worker;
    boolean closing;

    EcoResearchLab() {
        super("Eco Research Lab | 研究ラボ");
        config = new ConfigEditor();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(840, 560));
        setSize(1120, 760);
        getContentPane().setBackground(BG);
        setLayout(new BorderLayout(8, 8));
        add(createHeader(), BorderLayout.NORTH);
        tabs.addTab("実験設定", config);
        tabs.addTab("結果と比較", createResults());
        tabs.addTab("マップ再生", replay);
        tabs.addTab("統計", summary);
        tabs.addTab("使い方", createHelp());
        add(tabs, BorderLayout.CENTER);
        add(createStatusBar(), BorderLayout.SOUTH);
        cancel.setEnabled(false);
        export.setEnabled(false);
        clear.setEnabled(false);
        start.addActionListener(e -> startExperiment());
        cancel.addActionListener(e -> cancelExperiment());
        export.addActionListener(e -> exportResults());
        clear.addActionListener(e -> clearResults());
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                closing = true;
                if (worker != null) worker.cancel(true);
                replay.stop();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) selectTrial();
        });
        setLocationRelativeTo(null);
    }

    static JPanel panel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setBackground(PANEL);
        return p;
    }

    static JLabel label(String text) {
        JLabel l = new JLabel(text);
        l.setForeground(TEXT);
        return l;
    }

    static void pad(JComponent c, int amount) {
        c.setBorder(BorderFactory.createEmptyBorder(amount, amount, amount, amount));
    }

    static void styleButton(AbstractButton b) {
        b.setBackground(new Color(45, 57, 74));
        b.setForeground(TEXT);
        b.setFocusPainted(false);
    }

    static void styleCheck(JCheckBox b) {
        b.setOpaque(false);
        b.setForeground(TEXT);
    }

    JPanel createHeader() {
        JPanel p = panel(new BorderLayout(12, 0));
        pad(p, 14);
        JLabel title = label("ECO RESEARCH LAB");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(GREEN);
        p.add(title, BorderLayout.WEST);
        p.add(label("条件設定・反復実験・結果比較"), BorderLayout.EAST);
        return p;
    }

    JPanel createStatusBar() {
        JPanel p = panel(new BorderLayout(12, 0));
        pad(p, 8);
        p.add(status, BorderLayout.CENTER);
        progress.setStringPainted(true);
        progress.setPreferredSize(new Dimension(200, 20));
        p.add(progress, BorderLayout.EAST);
        return p;
    }

    JPanel createResults() {
        JPanel p = panel(new BorderLayout(8, 8));
        pad(p, 10);
        table.setBackground(BG);
        table.setForeground(TEXT);
        table.setSelectionBackground(new Color(48, 80, 115));
        table.setSelectionForeground(Color.WHITE);
        table.setRowHeight(25);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane list = new JScrollPane(table);
        list.setPreferredSize(new Dimension(800, 155));
        JPanel bottom = panel(new BorderLayout());
        bottom.add(list);
        JPanel buttons = panel(new FlowLayout(FlowLayout.RIGHT));
        styleButton(export);
        styleButton(clear);
        buttons.add(export);
        buttons.add(clear);
        JButton compare = new JButton("指定 Tick を比較");
        styleButton(compare);
        compare.addActionListener(e -> compareAtTick());
        buttons.add(compare);
        JButton reuse = new JButton("選択した条件を再利用");
        styleButton(reuse);
        reuse.addActionListener(e -> reuseSettings());
        buttons.add(reuse);
        bottom.add(buttons, BorderLayout.SOUTH);
        p.add(bottom, BorderLayout.SOUTH);
        JPanel graph = panel(new BorderLayout());
        JPanel options = panel(new FlowLayout(FlowLayout.LEFT));
        for (JCheckBox box : List.of(showHerb, showPred, showFood, normalize)) {
            styleCheck(box);
            box.addActionListener(e -> plot.repaint());
            options.add(box);
        }
        graph.add(options, BorderLayout.NORTH);
        graph.add(plot, BorderLayout.CENTER);
        p.add(graph, BorderLayout.CENTER);
        return p;
    }

    void selectTrial() {
        int index = table.getSelectedRow();
        if (index >= 0 && index < trials.size()) {
            replay.setTrial(trials.get(index));
        } else {
            replay.setTrial(null);
        }
        plot.repaint();
        summary.repaint();
        summary.rebuild();
    }

    void reuseSettings() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= trials.size()) {
            JOptionPane.showMessageDialog(this, "結果の行を選択してください");
            return;
        }
        Trial trial = trials.get(row);
        Experiment e = trial.config;
        config.herb.setValue(e.herb);
        config.pred.setValue(e.pred);
        config.food.setValue(e.food);
        config.duration.setValue(e.duration);
        config.repeats.setValue(e.repeats);
        config.seed.setText(Long.toString(trial.seed));
        config.growth.setValue((int) Math.round(e.growth * 100));
        config.mutation.setValue((int) Math.round(e.mutation * 100));
        tabs.setSelectedIndex(0);
        status.setText("選択した実験の条件を読み込みました");
    }

    void startExperiment() {
        if (worker != null) return;
        Experiment settings;
        try {
            settings = config.read();
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "入力を確認",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        start.setEnabled(false);
        cancel.setEnabled(true);
        clear.setEnabled(false);
        progress.setValue(0);
        status.setText("実験を実行中");
        worker = new SwingWorker<List<Trial>, Integer>() {
            protected List<Trial> doInBackground() {
                ArrayList<Trial> result = new ArrayList<>();
                for (int i = 0; i < settings.repeats && !isCancelled(); i++) {
                    Trial trial = simulate(settings, i, this::isCancelled,
                            percent -> publish((iHolder[0] * 100 + percent) / settings.repeats));
                    if (trial != null) result.add(trial);
                    iHolder[0]++;
                }
                return result;
            }
            final int[] iHolder = {0};
            protected void process(List<Integer> values) {
                if (!values.isEmpty()) progress.setValue(values.get(values.size() - 1));
            }
            protected void done() {
                try {
                    if (!isCancelled()) {
                        List<Trial> result = get();
                        trials.addAll(result);
                        tableModel.fireTableDataChanged();
                        progress.setValue(100);
                        status.setText(result.size() + " 回の実験が完了しました");
                        if (!trials.isEmpty()) table.setRowSelectionInterval(trials.size() - 1, trials.size() - 1);
                        tabs.setSelectedIndex(1);
                    } else {
                        status.setText("実験を中止しました");
                        progress.setValue(0);
                    }
                } catch (Exception ex) {
                    status.setText("実験を完了できませんでした");
                    if (!closing) JOptionPane.showMessageDialog(EcoResearchLab.this,
                            ex.toString(), "実験エラー", JOptionPane.ERROR_MESSAGE);
                } finally {
                    worker = null;
                    start.setEnabled(true);
                    cancel.setEnabled(false);
                    export.setEnabled(!trials.isEmpty());
                    clear.setEnabled(!trials.isEmpty());
                    plot.repaint();
                    summary.repaint();
                }
            }
        };
        worker.execute();
    }

    void cancelExperiment() {
        if (worker != null) {
            worker.cancel(true);
            cancel.setEnabled(false);
        }
    }

    void clearResults() {
        if (trials.isEmpty()) return;
        int answer = JOptionPane.showConfirmDialog(this, "実験結果を消去しますか？",
                "結果の消去", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        trials.clear();
        tableModel.fireTableDataChanged();
        replay.setTrial(null);
        export.setEnabled(false);
        clear.setEnabled(false);
        progress.setValue(0);
        status.setText("結果を消去しました");
        plot.repaint();
        summary.repaint();
    }

    void exportResults() {
        if (trials.isEmpty()) return;
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CSV", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = Paths.get(path + ".csv");
        }
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                "上書きしますか？", "CSV出力", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try (BufferedWriter out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            out.write("trial,seed,tick,herbivores,predators,food,mean_herb_energy,mean_pred_energy");
            out.newLine();
            for (int i = 0; i < trials.size(); i++) {
                Trial trial = trials.get(i);
                for (Frame f : trial.frames) {
                    out.write(String.format(Locale.ROOT, "%d,%d,%d,%d,%d,%d,%.3f,%.3f",
                            i + 1, trial.seed, f.tick, f.herb, f.pred, f.food,
                            f.herbEnergy, f.predEnergy));
                    out.newLine();
                }
            }
            status.setText("CSVを保存しました");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
        }
    }

    JComponent createHelp() {
        JTextArea help = new JTextArea();
        help.setEditable(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setBackground(PANEL);
        help.setForeground(TEXT);
        help.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        help.setText("研究ラボの使い方\n\n"
                + "1. 実験設定で初期個体数、餌の発生率、突然変異率を設定します。\n\n"
                + "2. シードを指定すると同じ条件の実験を再現できます。\n\n"
                + "3. 反復回数を指定して実験を開始します。各回のシードは1ずつ増えます。\n\n"
                + "4. 結果と比較で個体数の推移を確認できます。選択した実験はマップ再生で観察できます。\n\n"
                + "5. 統計では最終個体数や平均値を確認できます。CSVには記録した時点のデータを出力します。\n\n"
                + "実験中は中止ボタンで停止できます。中止した実験の途中結果は保存されません。");
        pad(help, 20);
        return new JScrollPane(help);
    }

    interface CancelCheck {
        boolean cancelled();
    }

    interface Progress {
        void update(int percent);
    }

    static Trial simulate(Experiment config, int index, CancelCheck cancel, Progress progress) {
        long seed = config.seed + index;
        EcoStudio.World world = new EcoStudio.World();
        world.reset(seed);
        world.agents.clear();
        world.pellets.clear();
        world.samples.clear();
        world.nextId = 0;
        world.growth = config.growth;
        world.mutation = config.mutation;
        for (int i = 0; i < config.herb; i++) world.addAgent(false);
        for (int i = 0; i < config.pred; i++) world.addAgent(true);
        for (int i = 0; i < config.food; i++) world.addFood();
        Trial trial = new Trial(seed, config);
        trial.frames.add(new Frame(world));
        int stride = Math.max(1, (config.duration + 119) / 120);
        for (int tick = 1; tick <= config.duration; tick++) {
            if (cancel.cancelled() || Thread.currentThread().isInterrupted()) return null;
            world.step();
            if (tick % stride == 0 || tick == config.duration) {
                trial.frames.add(new Frame(world));
                progress.update(tick * 100 / config.duration);
            }
        }
        return trial;
    }

    static class Experiment {
        final int herb;
        final int pred;
        final int food;
        final int duration;
        final int repeats;
        final long seed;
        final double growth;
        final double mutation;

        Experiment(int herb, int pred, int food, int duration, int repeats,
                long seed, double growth, double mutation) {
            this.herb = herb;
            this.pred = pred;
            this.food = food;
            this.duration = duration;
            this.repeats = repeats;
            this.seed = seed;
            this.growth = growth;
            this.mutation = mutation;
        }
    }

    static class Trial {
        final long seed;
        final Experiment config;
        final ArrayList<Frame> frames = new ArrayList<>();

        Trial(long seed, Experiment config) {
            this.seed = seed;
            this.config = config;
        }

        Frame last() {
            return frames.get(frames.size() - 1);
        }

        int peak(boolean predator) {
            int peak = 0;
            for (Frame f : frames) peak = Math.max(peak, predator ? f.pred : f.herb);
            return peak;
        }

        int extinction(boolean predator) {
            for (Frame f : frames) {
                if ((predator ? f.pred : f.herb) == 0) return f.tick;
            }
            return -1;
        }
    }

    static class Frame {
        final int tick;
        final int herb;
        final int pred;
        final int food;
        final double herbEnergy;
        final double predEnergy;
        final float[] agents;
        final float[] pellets;

        Frame(EcoStudio.World world) {
            tick = world.tick;
            herb = world.count(false);
            pred = world.count(true);
            food = world.foodCount();
            agents = new float[world.agents.size() * 4];
            pellets = new float[world.pellets.size() * 2];
            double he = 0;
            double pe = 0;
            int i = 0;
            for (EcoStudio.Agent a : world.agents) {
                agents[i++] = (float) a.x;
                agents[i++] = (float) a.y;
                agents[i++] = a.predator ? 1 : 0;
                agents[i++] = (float) a.energy;
                if (a.predator) pe += a.energy;
                else he += a.energy;
            }
            i = 0;
            for (EcoStudio.Pellet p : world.pellets) {
                pellets[i++] = (float) p.x;
                pellets[i++] = (float) p.y;
            }
            herbEnergy = herb == 0 ? 0 : he / herb;
            predEnergy = pred == 0 ? 0 : pe / pred;
        }
    }

    class ConfigEditor extends JPanel {
        final JSpinner herb = number(36, 0, EcoStudio.World.MAX_AGENTS);
        final JSpinner pred = number(7, 0, EcoStudio.World.MAX_AGENTS);
        final JSpinner food = number(85, 0, EcoStudio.World.MAX_FOOD);
        final JSpinner duration = number(1200, 10, 6000);
        final JSpinner repeats = number(3, 1, 8);
        final JTextField seed = new JTextField("42", 14);
        final JSlider growth = percent(38, 100);
        final JSlider mutation = percent(12, 50);
        final JLabel growthValue = label("38%");
        final JLabel mutationValue = label("12%");
        final JComboBox<String> presets = new JComboBox<>(new String[] {
                "標準", "豊かな草原", "乾燥地帯", "捕食者が多い環境", "少数個体"
        });
        final JLabel capacity = label("");
        final JButton randomSeed = new JButton("ランダムシード");
        final JButton saveSettings = new JButton("設定を保存");
        final JButton loadSettings = new JButton("設定を読込");

        ConfigEditor() {
            super(new BorderLayout(12, 12));
            setBackground(PANEL);
            pad(this, 16);
            JPanel form = panel(new GridBagLayout());
            int row = 0;
            row(form, row++, "環境プリセット", presets, "初期条件をまとめて変更します");
            row(form, row++, "草食者の初期数", herb, "開始時の草食者の数");
            row(form, row++, "捕食者の初期数", pred, "開始時の捕食者の数");
            row(form, row++, "餌の初期数", food, "地図上に置く餌の数");
            row(form, row++, "実験時間", duration, "シミュレーションのステップ数");
            row(form, row++, "反復回数", repeats, "同じ条件で実行する回数");
            JPanel seedPanel = panel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            seedPanel.add(seed);
            seedPanel.add(randomSeed);
            row(form, row++, "乱数シード", seedPanel, "再現性のための整数");
            row(form, row++, "餌の発生率", sliderPanel(growth, growthValue), "各ステップの発生確率");
            row(form, row++, "突然変異率", sliderPanel(mutation, mutationValue), "遺伝形質の変動量");
            JPanel formWrap = panel(new BorderLayout());
            formWrap.add(form, BorderLayout.NORTH);
            JScrollPane scroll = new JScrollPane(formWrap);
            scroll.setBorder(null);
            add(scroll, BorderLayout.CENTER);
            JPanel footer = panel(new BorderLayout());
            footer.add(capacity, BorderLayout.WEST);
            JPanel actions = panel(new FlowLayout(FlowLayout.RIGHT));
            actions.add(saveSettings);
            actions.add(loadSettings);
            styleButton(start);
            styleButton(cancel);
            actions.add(start);
            actions.add(cancel);
            footer.add(actions, BorderLayout.EAST);
            add(footer, BorderLayout.SOUTH);
            presets.addActionListener(e -> applyPreset(presets.getSelectedIndex()));
            herb.addChangeListener(e -> updateCapacity());
            pred.addChangeListener(e -> updateCapacity());
            growth.addChangeListener(e -> growthValue.setText(growth.getValue() + "%"));
            mutation.addChangeListener(e -> mutationValue.setText(mutation.getValue() + "%"));
            randomSeed.addActionListener(e -> seed.setText(Long.toString(new Random().nextLong())));
            saveSettings.addActionListener(e -> saveConfig());
            loadSettings.addActionListener(e -> loadConfig());
            updateCapacity();
        }

        JSpinner number(int value, int min, int max) {
            return new JSpinner(new SpinnerNumberModel(value, min, max, 1));
        }

        JSlider percent(int value, int max) {
            JSlider slider = new JSlider(0, max, value);
            slider.setOpaque(false);
            slider.setMajorTickSpacing(max / 5);
            slider.setPaintTicks(true);
            return slider;
        }

        JPanel sliderPanel(JSlider slider, JLabel value) {
            JPanel p = panel(new BorderLayout(8, 0));
            p.add(slider, BorderLayout.CENTER);
            p.add(value, BorderLayout.EAST);
            return p;
        }

        void row(JPanel form, int index, String title, JComponent editor, String hint) {
            GridBagConstraints c = new GridBagConstraints();
            c.gridy = index;
            c.insets = new Insets(5, 8, 5, 8);
            c.anchor = GridBagConstraints.WEST;
            c.gridx = 0;
            form.add(label(title), c);
            c.gridx = 1;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            editor.setToolTipText(hint);
            form.add(editor, c);
        }

        void updateCapacity() {
            int total = ((Number) herb.getValue()).intValue() + ((Number) pred.getValue()).intValue();
            capacity.setText("初期個体数 " + total + " / " + EcoStudio.World.MAX_AGENTS);
            capacity.setForeground(total > EcoStudio.World.MAX_AGENTS ? RED : GREEN);
        }

        void applyPreset(int index) {
            int[][] values = {
                    {36, 7, 85, 38, 12},
                    {60, 8, 180, 85, 10},
                    {30, 4, 30, 12, 20},
                    {40, 20, 100, 48, 15},
                    {8, 3, 40, 45, 18}
            };
            if (index < 0 || index >= values.length) return;
            int[] v = values[index];
            herb.setValue(v[0]);
            pred.setValue(v[1]);
            food.setValue(v[2]);
            growth.setValue(v[3]);
            mutation.setValue(v[4]);
        }

        Experiment read() {
            try {
                herb.commitEdit();
                pred.commitEdit();
                food.commitEdit();
                duration.commitEdit();
                repeats.commitEdit();
            } catch (java.text.ParseException ex) {
                throw new IllegalArgumentException("数値欄を確認してください");
            }
            int h = ((Number) herb.getValue()).intValue();
            int p = ((Number) pred.getValue()).intValue();
            if (h + p > EcoStudio.World.MAX_AGENTS) {
                throw new IllegalArgumentException("初期個体数の合計が上限を超えています");
            }
            long s;
            try {
                s = Long.parseLong(seed.getText().trim());
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("シードには整数を入力してください");
            }
            int d = ((Number) duration.getValue()).intValue();
            int r = ((Number) repeats.getValue()).intValue();
            if (s > Long.MAX_VALUE - r) throw new IllegalArgumentException("シードが大きすぎます");
            return new Experiment(h, p, ((Number) food.getValue()).intValue(), d, r,
                    s, growth.getValue() / 100.0, mutation.getValue() / 100.0);
        }

        void saveConfig() {
            Experiment e;
            try {
                e = read();
            } catch (IllegalArgumentException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage());
                return;
            }
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("実験設定", "properties"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Path path = chooser.getSelectedFile().toPath();
            if (!path.toString().endsWith(".properties")) {
                path = Paths.get(path + ".properties");
            }
            if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                    "上書きしますか？", "設定保存", JOptionPane.YES_NO_OPTION)
                    != JOptionPane.YES_OPTION) return;
            Properties props = new Properties();
            props.setProperty("herb", Integer.toString(e.herb));
            props.setProperty("pred", Integer.toString(e.pred));
            props.setProperty("food", Integer.toString(e.food));
            props.setProperty("duration", Integer.toString(e.duration));
            props.setProperty("repeats", Integer.toString(e.repeats));
            props.setProperty("seed", Long.toString(e.seed));
            props.setProperty("growth", Double.toString(e.growth));
            props.setProperty("mutation", Double.toString(e.mutation));
            try (Writer out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                props.store(out, "Eco Research Lab");
                status.setText("実験設定を保存しました");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
            }
        }

        int readInt(Properties props, String key, int min, int max) {
            int value = Integer.parseInt(props.getProperty(key));
            if (value < min || value > max) throw new IllegalArgumentException(key + " が範囲外です");
            return value;
        }

        int readPercent(Properties props, String key, int max) {
            double value = Double.parseDouble(props.getProperty(key));
            if (!Double.isFinite(value) || value < 0 || value > max / 100.0) {
                throw new IllegalArgumentException(key + " が範囲外です");
            }
            return (int) Math.round(value * 100);
        }

        void loadConfig() {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("実験設定", "properties"));
            if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Properties props = new Properties();
            try (Reader in = Files.newBufferedReader(chooser.getSelectedFile().toPath(),
                    StandardCharsets.UTF_8)) {
                props.load(in);
                int h = readInt(props, "herb", 0, EcoStudio.World.MAX_AGENTS);
                int p = readInt(props, "pred", 0, EcoStudio.World.MAX_AGENTS);
                int f = readInt(props, "food", 0, EcoStudio.World.MAX_FOOD);
                int d = readInt(props, "duration", 10, 6000);
                int r = readInt(props, "repeats", 1, 8);
                long s = Long.parseLong(props.getProperty("seed"));
                int g = readPercent(props, "growth", 100);
                int m = readPercent(props, "mutation", 50);
                if (h + p > EcoStudio.World.MAX_AGENTS || s > Long.MAX_VALUE - r) {
                    throw new IllegalArgumentException("個体数またはシードが範囲外です");
                }
                herb.setValue(h);
                pred.setValue(p);
                food.setValue(f);
                duration.setValue(d);
                repeats.setValue(r);
                seed.setText(Long.toString(s));
                growth.setValue(g);
                mutation.setValue(m);
                status.setText("実験設定を読み込みました");
            } catch (IOException | RuntimeException ex) {
                JOptionPane.showMessageDialog(this, "設定を読み込めませんでした\n" + ex.getMessage(),
                        "読込エラー", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    class TrialTable extends AbstractTableModel {
        final String[] columns = {"実験", "シード", "時間", "草食 最終", "捕食 最終", "草食 最大", "捕食 最大"};

        public int getRowCount() {
            return trials.size();
        }

        public int getColumnCount() {
            return columns.length;
        }

        public String getColumnName(int column) {
            return columns[column];
        }

        public Object getValueAt(int row, int column) {
            Trial t = trials.get(row);
            switch (column) {
                case 0: return row + 1;
                case 1: return t.seed;
                case 2: return t.last().tick;
                case 3: return t.last().herb;
                case 4: return t.last().pred;
                case 5: return t.peak(false);
                case 6: return t.peak(true);
                default: return "";
            }
        }

        public boolean isCellEditable(int row, int column) {
            return false;
        }
    }

    class Plot extends JPanel {
        Plot() {
            setBackground(BG);
            setPreferredSize(new Dimension(700, 330));
        }

        double value(Frame f, int series) {
            double v = series == 0 ? f.herb : series == 1 ? f.pred : f.food;
            if (normalize.isSelected()) {
                double initial = series == 0 ? f.herb + f.pred : f.herb + f.pred;
                if (series == 2) return v;
                return initial == 0 ? 0 : v * 100 / initial;
            }
            return v;
        }

        boolean visibleSeries(int series) {
            if (series == 0) return showHerb.isSelected();
            if (series == 1) return showPred.isSelected();
            return showFood.isSelected() && !normalize.isSelected();
        }

        Color seriesColor(int series) {
            return series == 0 ? GREEN : series == 1 ? RED : GOLD;
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int left = 58;
            int top = 38;
            int width = Math.max(1, getWidth() - left - 24);
            int height = Math.max(1, getHeight() - top - 35);
            double max = normalize.isSelected() ? 100 : 10;
            int end = 1;
            for (Trial t : trials) {
                end = Math.max(end, t.last().tick);
                for (Frame f : t.frames) {
                    for (int s = 0; s < 3; s++) {
                        if (visibleSeries(s)) max = Math.max(max, value(f, s));
                    }
                }
            }
            max = Math.ceil(max / 10) * 10;
            g.setColor(TEXT);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 16));
            g.drawString("実験結果の推移", 14, 23);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            drawGrid(g, left, top, width, height, max, end);
            if (trials.isEmpty()) {
                g.setColor(MUTED);
                g.drawString("実験を開始するとグラフが表示されます", left + 15, top + 35);
            }
            int selected = table.getSelectedRow();
            for (int i = 0; i < trials.size(); i++) {
                drawTrial(g, trials.get(i), i == selected, left, top, width, height, max, end);
            }
            g.dispose();
        }

        void drawGrid(Graphics2D g, int x, int y, int w, int h, double max, int end) {
            for (int i = 0; i <= 5; i++) {
                int py = y + h - h * i / 5;
                g.setColor(new Color(50, 62, 78));
                g.drawLine(x, py, x + w, py);
                g.setColor(MUTED);
                g.drawString(Long.toString(Math.round(max * i / 5)), 4, py + 4);
                int px = x + w * i / 5;
                g.setColor(new Color(50, 62, 78));
                g.drawLine(px, y, px, y + h);
                g.setColor(MUTED);
                g.drawString(Integer.toString(end * i / 5), px - 8, y + h + 18);
            }
        }

        void drawTrial(Graphics2D g, Trial trial, boolean selected, int x, int y,
                       int w, int h, double max, int end) {
            for (int series = 0; series < 3; series++) {
                if (!visibleSeries(series)) continue;
                Color c = seriesColor(series);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), selected ? 255 : 110));
                g.setStroke(new BasicStroke(selected ? 2.5f : 1.2f));
                Path2D path = new Path2D.Double();
                boolean first = true;
                for (Frame f : trial.frames) {
                    double px = x + w * f.tick / (double) end;
                    double py = y + h - h * value(f, series) / max;
                    if (first) path.moveTo(px, py);
                    else path.lineTo(px, py);
                    first = false;
                }
                g.draw(path);
            }
        }
    }

    class Replay extends JPanel {
        final ReplayMap map = new ReplayMap();
        final JSlider timeline = new JSlider(0, 0, 0);
        final JButton play = new JButton("再生");
        final JButton first = new JButton("先頭");
        final JButton previous = new JButton("前へ");
        final JButton next = new JButton("次へ");
        final JButton last = new JButton("最後");
        final JButton seekHerb = new JButton("草食の絶滅へ");
        final JButton seekPred = new JButton("捕食の絶滅へ");
        final JButton image = new JButton("画像保存");
        final JComboBox<String> pace = new JComboBox<>(new String[] {"0.5倍", "1倍", "2倍", "4倍"});
        final JCheckBox foodVisible = new JCheckBox("餌を表示", true);
        final JCheckBox energyVisible = new JCheckBox("エネルギー", false);
        final JLabel info = label("結果と比較から実験を選択してください");
        final javax.swing.Timer timer;
        Trial trial;

        Replay() {
            super(new BorderLayout(8, 8));
            setBackground(BG);
            pad(this, 10);
            add(map, BorderLayout.CENTER);
            JPanel bottom = panel(new BorderLayout(8, 8));
            JPanel controls = panel(new FlowLayout(FlowLayout.LEFT));
            for (JButton b : List.of(first, previous, play, next, last, seekHerb, seekPred, image)) {
                styleButton(b);
                controls.add(b);
            }
            pace.setSelectedIndex(1);
            controls.add(pace);
            controls.add(foodVisible);
            controls.add(energyVisible);
            styleCheck(foodVisible);
            styleCheck(energyVisible);
            bottom.add(controls, BorderLayout.NORTH);
            bottom.add(timeline, BorderLayout.CENTER);
            bottom.add(info, BorderLayout.SOUTH);
            add(bottom, BorderLayout.SOUTH);
            timeline.setOpaque(false);
            timer = new javax.swing.Timer(100, e -> advance());
            play.addActionListener(e -> {
                if (timer.isRunning()) stop();
                else if (trial != null) {
                    if (timeline.getValue() == timeline.getMaximum()) timeline.setValue(0);
                    timer.start();
                    play.setText("停止");
                }
            });
            first.addActionListener(e -> jump(0));
            previous.addActionListener(e -> jump(timeline.getValue() - 1));
            next.addActionListener(e -> jump(timeline.getValue() + 1));
            last.addActionListener(e -> jump(timeline.getMaximum()));
            seekHerb.addActionListener(e -> seekExtinction(false));
            seekPred.addActionListener(e -> seekExtinction(true));
            image.addActionListener(e -> saveImage());
            timeline.addChangeListener(e -> updateFrame());
            foodVisible.addActionListener(e -> map.repaint());
            energyVisible.addActionListener(e -> map.repaint());
            setTrial(null);
        }

        void setTrial(Trial value) {
            stop();
            trial = value;
            timeline.setMinimum(0);
            timeline.setMaximum(value == null ? 0 : Math.max(0, value.frames.size() - 1));
            timeline.setValue(0);
            boolean enabled = value != null;
            for (JComponent c : List.of(timeline, play, first, previous, next, last,
                    seekHerb, seekPred, image, pace)) c.setEnabled(enabled);
            updateFrame();
        }

        void stop() {
            if (timer != null) timer.stop();
            play.setText("再生");
        }

        void jump(int index) {
            stop();
            timeline.setValue(Math.max(0, Math.min(timeline.getMaximum(), index)));
        }

        void advance() {
            if (trial == null) {
                stop();
                return;
            }
            double[] rates = {0.5, 1, 2, 4};
            int step = pace.getSelectedIndex() == 0 ? 1 : (int) rates[pace.getSelectedIndex()];
            if (pace.getSelectedIndex() == 0 && (System.currentTimeMillis() / 100) % 2 == 0) return;
            timeline.setValue(Math.min(timeline.getMaximum(), timeline.getValue() + step));
            if (timeline.getValue() >= timeline.getMaximum()) stop();
        }

        void seekExtinction(boolean predator) {
            if (trial == null) return;
            for (int i = 0; i < trial.frames.size(); i++) {
                Frame f = trial.frames.get(i);
                if ((predator ? f.pred : f.herb) == 0) {
                    jump(i);
                    return;
                }
            }
            info.setText("記録された範囲では絶滅していません");
        }

        Frame current() {
            if (trial == null || trial.frames.isEmpty()) return null;
            int index = Math.max(0, Math.min(trial.frames.size() - 1, timeline.getValue()));
            return trial.frames.get(index);
        }

        void updateFrame() {
            Frame f = current();
            if (f == null) info.setText("結果と比較から実験を選択してください");
            else info.setText("Seed " + trial.seed + "   Tick " + f.tick + "   草食 "
                    + f.herb + "   捕食 " + f.pred + "   餌 " + f.food);
            map.repaint();
        }

        void saveImage() {
            if (current() == null || map.getWidth() < 1 || map.getHeight() < 1) return;
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("PNG画像", "png"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Path path = chooser.getSelectedFile().toPath();
            if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                path = Paths.get(path + ".png");
            }
            if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                    "上書きしますか？", "画像保存", JOptionPane.YES_NO_OPTION)
                    != JOptionPane.YES_OPTION) return;
            java.awt.image.BufferedImage canvas = new java.awt.image.BufferedImage(
                    map.getWidth(), map.getHeight(), java.awt.image.BufferedImage.TYPE_INT_RGB);
            Graphics2D g = canvas.createGraphics();
            map.paint(g);
            g.dispose();
            try {
                javax.imageio.ImageIO.write(canvas, "png", path.toFile());
                info.setText("画像を保存しました");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
            }
        }

        class ReplayMap extends JPanel {
            ReplayMap() {
                setBackground(BG);
                setPreferredSize(new Dimension(700, 420));
            }

            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g = (Graphics2D) graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Frame frame = current();
                if (frame == null) {
                    g.setColor(MUTED);
                    g.drawString("実験結果を選択すると再生できます", 20, 30);
                    g.dispose();
                    return;
                }
                double scale = Math.max(0.01, Math.min(getWidth() / (double) EcoStudio.World.W,
                        getHeight() / (double) EcoStudio.World.H));
                double ox = (getWidth() - EcoStudio.World.W * scale) / 2;
                double oy = (getHeight() - EcoStudio.World.H * scale) / 2;
                g.translate(ox, oy);
                g.scale(scale, scale);
                g.clip(new Rectangle2D.Double(0, 0, EcoStudio.World.W, EcoStudio.World.H));
                g.setColor(new Color(25, 43, 45));
                g.fillRect(0, 0, EcoStudio.World.W, EcoStudio.World.H);
                if (foodVisible.isSelected()) {
                    g.setColor(GOLD);
                    for (int i = 0; i < frame.pellets.length; i += 2) {
                        g.fill(new Ellipse2D.Float(frame.pellets[i] - 2,
                                frame.pellets[i + 1] - 2, 4, 4));
                    }
                }
                for (int i = 0; i < frame.agents.length; i += 4) {
                    float x = frame.agents[i];
                    float y = frame.agents[i + 1];
                    boolean predator = frame.agents[i + 2] > 0;
                    float radius = predator ? 7 : 5;
                    g.setColor(predator ? RED : GREEN);
                    g.fill(new Ellipse2D.Float(x - radius, y - radius, radius * 2, radius * 2));
                    if (energyVisible.isSelected()) {
                        float fraction = Math.max(0, Math.min(1, frame.agents[i + 3] / 200));
                        g.setColor(BG);
                        g.fillRect((int) x - 8, (int) y - 12, 16, 3);
                        g.setColor(BLUE);
                        g.fillRect((int) x - 8, (int) y - 12, (int) (16 * fraction), 3);
                    }
                }
                g.dispose();
            }
        }
    }

    static class Statistics {
        int count;
        double mean;
        double variance;
        double minimum = Double.POSITIVE_INFINITY;
        double maximum = Double.NEGATIVE_INFINITY;

        void add(double value) {
            count++;
            double delta = value - mean;
            mean += delta / count;
            variance += delta * (value - mean);
            minimum = Math.min(minimum, value);
            maximum = Math.max(maximum, value);
        }

        double deviation() {
            return count < 2 ? 0 : Math.sqrt(Math.max(0, variance / (count - 1)));
        }

        String range() {
            if (count == 0) return "—";
            return String.format(Locale.ROOT, "%.1f ～ %.1f", minimum, maximum);
        }
    }

    class Summary extends JPanel {
        final JTextArea report = new JTextArea();
        final JButton copy = new JButton("レポートを保存");
        final JCheckBox selectedOnly = new JCheckBox("選択した実験を表示");
        final JComboBox<String> baseline = new JComboBox<>(new String[] {
                "基準との比較なし", "最初の実験を基準", "直前の実験を基準"
        });

        Summary() {
            super(new BorderLayout(8, 8));
            setBackground(PANEL);
            pad(this, 12);
            report.setEditable(false);
            report.setBackground(BG);
            report.setForeground(TEXT);
            report.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
            report.setMargin(new Insets(18, 18, 18, 18));
            add(new JScrollPane(report), BorderLayout.CENTER);
            JPanel toolbar = panel(new FlowLayout(FlowLayout.LEFT));
            styleCheck(selectedOnly);
            styleButton(copy);
            toolbar.add(selectedOnly);
            toolbar.add(baseline);
            toolbar.add(copy);
            add(toolbar, BorderLayout.NORTH);
            selectedOnly.addActionListener(e -> rebuild());
            baseline.addActionListener(e -> rebuild());
            copy.addActionListener(e -> saveReport());
        }

        List<Trial> visibleTrials() {
            int row = table.getSelectedRow();
            if (selectedOnly.isSelected() && row >= 0 && row < trials.size()) {
                return List.of(trials.get(row));
            }
            return new ArrayList<>(trials);
        }

        Statistics measure(List<Trial> list, int metric) {
            Statistics stats = new Statistics();
            for (Trial t : list) {
                Frame f = t.last();
                switch (metric) {
                    case 0: stats.add(f.herb); break;
                    case 1: stats.add(f.pred); break;
                    case 2: stats.add(f.food); break;
                    case 3: stats.add(t.peak(false)); break;
                    case 4: stats.add(t.peak(true)); break;
                    case 5: stats.add(f.herbEnergy); break;
                    case 6: stats.add(f.predEnergy); break;
                    default: break;
                }
            }
            return stats;
        }

        void line(StringBuilder out, String name, Statistics stats) {
            out.append(name).append("\n");
            out.append(String.format(Locale.ROOT, "  平均 %.2f    標準偏差 %.2f%n",
                    stats.mean, stats.deviation()));
            out.append("  範囲 ").append(stats.range()).append("\n\n");
        }

        void rebuild() {
            List<Trial> list = visibleTrials();
            if (list.isEmpty()) {
                report.setText("実験結果がありません。実験設定から開始してください。");
                copy.setEnabled(false);
                return;
            }
            copy.setEnabled(true);
            StringBuilder out = new StringBuilder();
            out.append("ECO RESEARCH LAB\n");
            out.append("実験レポート\n");
            out.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
            out.append("対象実験数  ").append(list.size()).append("\n\n");
            line(out, "最終草食者数", measure(list, 0));
            line(out, "最終捕食者数", measure(list, 1));
            line(out, "最終餌数", measure(list, 2));
            line(out, "草食者の最大数", measure(list, 3));
            line(out, "捕食者の最大数", measure(list, 4));
            line(out, "最終草食者エネルギー", measure(list, 5));
            line(out, "最終捕食者エネルギー", measure(list, 6));
            int herbExtinct = 0;
            int predExtinct = 0;
            for (Trial t : list) {
                if (t.extinction(false) >= 0) herbExtinct++;
                if (t.extinction(true) >= 0) predExtinct++;
            }
            out.append("記録上の絶滅\n");
            out.append("  草食者 ").append(herbExtinct).append(" / ").append(list.size()).append("\n");
            out.append("  捕食者 ").append(predExtinct).append(" / ").append(list.size()).append("\n\n");
            out.append("各実験\n");
            for (Trial t : list) {
                out.append("  Seed ").append(t.seed);
                out.append("  Tick ").append(t.last().tick);
                out.append("  草食 ").append(t.last().herb);
                out.append("  捕食 ").append(t.last().pred).append("\n");
            }
            int mode = baseline.getSelectedIndex();
            if (mode > 0 && trials.size() > 1) {
                out.append("\n基準との差\n");
                int selectedRow = table.getSelectedRow();
                for (int i = 1; i < trials.size(); i++) {
                    if (selectedOnly.isSelected() && selectedRow >= 0 && i != selectedRow) continue;
                    Trial reference = trials.get(mode == 1 ? 0 : i - 1);
                    Trial current = trials.get(i);
                    Frame a = reference.last();
                    Frame b = current.last();
                    out.append("  実験 ").append(i + 1);
                    out.append(" / 基準 Seed ").append(reference.seed).append("\n");
                    out.append(String.format(Locale.ROOT,
                            "    草食 %+d  捕食 %+d  餌 %+d%n",
                            b.herb - a.herb, b.pred - a.pred, b.food - a.food));
                }
            }
            report.setText(out.toString());
            report.setCaretPosition(0);
        }

        void saveReport() {
            if (trials.isEmpty()) return;
            rebuild();
            JFileChooser chooser = new JFileChooser();
            chooser.setFileFilter(new FileNameExtensionFilter("テキスト", "txt"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            Path path = chooser.getSelectedFile().toPath();
            if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".txt")) {
                path = Paths.get(path + ".txt");
            }
            if (Files.exists(path) && JOptionPane.showConfirmDialog(this,
                    "上書きしますか？", "レポート保存", JOptionPane.YES_NO_OPTION)
                    != JOptionPane.YES_OPTION) return;
            try {
                Files.writeString(path, report.getText(), StandardCharsets.UTF_8);
                status.setText("レポートを保存しました");
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    static Frame nearestFrame(Trial trial, int tick) {
        Frame best = trial.frames.get(0);
        for (Frame frame : trial.frames) {
            if (Math.abs(frame.tick - tick) < Math.abs(best.tick - tick)) best = frame;
        }
        return best;
    }

    void compareAtTick() {
        if (trials.isEmpty()) {
            JOptionPane.showMessageDialog(this, "先に実験を実行してください");
            return;
        }
        String input = JOptionPane.showInputDialog(this, "比較する Tick を入力してください", "100");
        if (input == null) return;
        int tick;
        try {
            tick = Integer.parseInt(input.trim());
            if (tick < 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "0以上の整数を入力してください");
            return;
        }
        String[] columns = {"実験", "Seed", "記録 Tick", "草食", "捕食", "餌", "草食平均 E", "捕食平均 E"};
        Object[][] rows = new Object[trials.size()][columns.length];
        for (int i = 0; i < trials.size(); i++) {
            Trial trial = trials.get(i);
            Frame frame = nearestFrame(trial, tick);
            rows[i] = new Object[] {i + 1, trial.seed, frame.tick, frame.herb, frame.pred,
                    frame.food, String.format(Locale.ROOT, "%.1f", frame.herbEnergy),
                    String.format(Locale.ROOT, "%.1f", frame.predEnergy)};
        }
        JTable comparison = new JTable(rows, columns);
        comparison.setFillsViewportHeight(true);
        comparison.setRowHeight(25);
        JScrollPane scroll = new JScrollPane(comparison);
        scroll.setPreferredSize(new Dimension(780, Math.min(420, 55 + rows.length * 26)));
        JOptionPane.showMessageDialog(this, scroll, "Tick 比較", JOptionPane.PLAIN_MESSAGE);
    }
}


final class EcoBrain implements Serializable {
    private static final long serialVersionUID = 1L;
    static final int ACTIONS = 8;
    static final int STATES = 9 * 9 * 3;
    static final int DECISION_INTERVAL = 6;
    static final double ALPHA = 0.18;
    static final double GAMMA = 0.92;
    final double[] q = new double[STATES * ACTIONS];
    final int[] visits = new int[STATES];
    long updates;
    double rewardMean;

    static class Observation {
        final int state;
        final double potential;

        Observation(int state, double potential) {
            this.state = state;
            this.potential = potential;
        }
    }

    static int direction(double dx, double dy) {
        double angle = Math.atan2(dy, dx);
        int sector = (int) Math.round(angle * ACTIONS / (2 * Math.PI));
        return Math.floorMod(sector, ACTIONS);
    }

    static Observation observe(EcoStudio.World world, EcoStudio.Agent agent,
            Set<Integer> dead) {
        double goalDistance = agent.sight;
        double threatDistance = agent.sight;
        double goalX = 0;
        double goalY = 0;
        double threatX = 0;
        double threatY = 0;
        boolean goalFound = false;
        boolean threatFound = false;
        if (!agent.predator) {
            for (EcoStudio.Pellet pellet : world.pellets) {
                double d = agent.distance(pellet.x, pellet.y);
                if (d < goalDistance) {
                    goalDistance = d;
                    goalX = pellet.x - agent.x;
                    goalY = pellet.y - agent.y;
                    goalFound = true;
                }
            }
        }
        for (EcoStudio.Agent other : world.agents) {
            if (other == agent || dead.contains(other.id)) continue;
            if (other.predator == agent.predator) continue;
            double d = agent.distance(other.x, other.y);
            if (agent.predator && d < goalDistance) {
                goalDistance = d;
                goalX = other.x - agent.x;
                goalY = other.y - agent.y;
                goalFound = true;
            } else if (!agent.predator && d < threatDistance) {
                threatDistance = d;
                threatX = other.x - agent.x;
                threatY = other.y - agent.y;
                threatFound = true;
            }
        }
        int goal = goalFound ? direction(goalX, goalY) : 8;
        int threat = threatFound ? direction(threatX, threatY) : 8;
        int energy = agent.energy < 35 ? 0 : agent.energy < 90 ? 1 : 2;
        int state = (goal * 9 + threat) * 3 + energy;
        double attraction = goalFound ? 1 - goalDistance / agent.sight : 0;
        double danger = threatFound ? 1 - threatDistance / agent.sight : 0;
        return new Observation(state, attraction - 1.5 * danger);
    }

    double exploration() {
        return Math.max(0.04, 0.35 * Math.exp(-updates / 50000.0));
    }

    int choose(int state, Random rng, boolean explore) {
        if (explore && rng.nextDouble() < exploration()) return rng.nextInt(ACTIONS);
        if (visits[state] == 0) {
            int goal = state / 27;
            int threat = (state / 3) % 9;
            if (threat < 8) return (threat + 4) % ACTIONS;
            if (goal < 8) return goal;
        }
        int offset = state * ACTIONS;
        double best = Double.NEGATIVE_INFINITY;
        int selected = 0;
        int ties = 0;
        for (int action = 0; action < ACTIONS; action++) {
            double value = q[offset + action];
            if (value > best) {
                best = value;
                selected = action;
                ties = 1;
            } else if (value == best) {
                ties++;
                if (rng.nextInt(ties) == 0) selected = action;
            }
        }
        return selected;
    }

    void update(int state, int action, double reward, int next, boolean terminal) {
        if (!Double.isFinite(reward)) return;
        reward = Math.max(-10, Math.min(10, reward));
        double future = 0;
        if (!terminal) {
            future = Double.NEGATIVE_INFINITY;
            int start = next * ACTIONS;
            for (int i = 0; i < ACTIONS; i++) future = Math.max(future, q[start + i]);
        }
        int index = state * ACTIONS + action;
        double target = reward + (terminal ? 0 : GAMMA * future);
        q[index] += ALPHA * (target - q[index]);
        if (visits[state] < Integer.MAX_VALUE) visits[state]++;
        updates++;
        rewardMean += (reward - rewardMean) / Math.min(updates, 1000);
    }

    int coveredStates() {
        int count = 0;
        for (int v : visits) if (v > 0) count++;
        return count;
    }

    EcoBrain copy() {
        EcoBrain brain = new EcoBrain();
        System.arraycopy(q, 0, brain.q, 0, q.length);
        System.arraycopy(visits, 0, brain.visits, 0, visits.length);
        brain.updates = updates;
        brain.rewardMean = rewardMean;
        return brain;
    }

    void write(DataOutputStream out) throws IOException {
        out.writeLong(updates);
        out.writeDouble(rewardMean);
        for (int v : visits) out.writeInt(v);
        for (double v : q) out.writeDouble(v);
    }

    static EcoBrain read(DataInputStream in) throws IOException {
        EcoBrain brain = new EcoBrain();
        brain.updates = in.readLong();
        brain.rewardMean = in.readDouble();
        if (brain.updates < 0 || !Double.isFinite(brain.rewardMean)) {
            throw new IOException("無効な学習データです");
        }
        for (int i = 0; i < brain.visits.length; i++) {
            int value = in.readInt();
            if (value < 0) throw new IOException("無効な訪問回数です");
            brain.visits[i] = value;
        }
        for (int i = 0; i < brain.q.length; i++) {
            double value = in.readDouble();
            if (!Double.isFinite(value) || Math.abs(value) > 1000) {
                throw new IOException("無効な方策値です");
            }
            brain.q[i] = value;
        }
        return brain;
    }
}

class EcoBrainConsole extends JFrame {
    static final int MAGIC = 0x45425131;
    static final int VERSION = 1;
    final EcoStudio studio;
    final JCheckBox enabled = new JCheckBox("学習方策で移動");
    final JCheckBox training = new JCheckBox("移動中に学習");
    final JSpinner episodes = new JSpinner(new SpinnerNumberModel(4, 1, 30, 1));
    final JSpinner duration = new JSpinner(new SpinnerNumberModel(600, 60, 6000, 60));
    final JTextField seed = new JTextField("12345", 12);
    final JButton train = new JButton("オフライン学習");
    final JButton evaluate = new JButton("従来移動と比較");
    final JButton cancel = new JButton("中止");
    final JButton apply = new JButton("学習結果を適用");
    final JButton save = new JButton("現在の方策を保存");
    final JButton load = new JButton("方策を読み込む");
    final JButton reset = new JButton("学習を初期化");
    final JLabel herbStatus = EcoStudio.label("");
    final JLabel predStatus = EcoStudio.label("");
    final JLabel status = EcoStudio.label("学習設定を確認してください");
    final JProgressBar progress = new JProgressBar(0, 100);
    final JTextArea report = new JTextArea(12, 60);
    final LearningPlot plot = new LearningPlot();
    final javax.swing.Timer refreshTimer;
    final ArrayList<Score> scores = new ArrayList<>();
    SwingWorker<Outcome, Integer> worker;
    Outcome pending;
    boolean closed;

    EcoBrainConsole(EcoStudio studio) {
        super("Eco AI | 強化学習");
        this.studio = studio;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(760, 530));
        setSize(1000, 720);
        getContentPane().setBackground(EcoStudio.BACK);
        setLayout(new BorderLayout(10, 10));
        add(header(), BorderLayout.NORTH);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("学習と評価", controls());
        tabs.addTab("学習曲線", plot);
        tabs.addTab("説明", help());
        add(tabs, BorderLayout.CENTER);
        add(footer(), BorderLayout.SOUTH);
        enabled.setSelected(studio.world.learningEnabled);
        training.setSelected(studio.world.trainingEnabled);
        enabled.addActionListener(e -> {
            studio.world.learningEnabled = enabled.isSelected();
            studio.world.clearLearningMemory();
        });
        training.addActionListener(e -> {
            studio.world.trainingEnabled = training.isSelected();
            studio.world.clearLearningMemory();
        });
        refreshTimer = new javax.swing.Timer(700, e -> {
            if (!studio.isDisplayable()) dispose();
            else refreshStats();
        });
        refreshTimer.start();
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                closed = true;
                refreshTimer.stop();
                if (worker != null) worker.cancel(true);
            }
        });
        cancel.setEnabled(false);
        apply.setEnabled(false);
        refreshStats();
        setLocationRelativeTo(studio);
    }

    JPanel header() {
        JPanel panel = EcoStudio.panel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel title = EcoStudio.label("ECO AI  /  Q-LEARNING");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(EcoStudio.GREEN);
        panel.add(title, BorderLayout.WEST);
        panel.add(EcoStudio.label("ローカル学習"), BorderLayout.EAST);
        return panel;
    }

    JPanel controls() {
        JPanel root = EcoStudio.panel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        JPanel top = EcoStudio.panel(new GridLayout(0, 1, 8, 8));
        JPanel live = EcoStudio.section("現在の個体群");
        JPanel liveBody = EcoStudio.panel(new GridLayout(0, 1, 4, 4));
        EcoStudio.styleCheck(enabled, enabled.isSelected());
        EcoStudio.styleCheck(training, training.isSelected());
        liveBody.add(enabled);
        liveBody.add(training);
        liveBody.add(herbStatus);
        liveBody.add(predStatus);
        live.add(liveBody);
        top.add(live);
        JPanel offline = EcoStudio.section("オフライン実験");
        JPanel form = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        form.add(EcoStudio.label("反復回数"));
        form.add(episodes);
        form.add(EcoStudio.label("ステップ"));
        form.add(duration);
        form.add(EcoStudio.label("シード"));
        form.add(seed);
        JPanel body = EcoStudio.panel(new BorderLayout());
        body.add(form, BorderLayout.NORTH);
        JPanel actions = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        for (JButton b : List.of(train, evaluate, cancel, apply)) {
            style(b);
            actions.add(b);
        }
        train.addActionListener(e -> run(false));
        evaluate.addActionListener(e -> run(true));
        cancel.addActionListener(e -> {
            if (worker != null) worker.cancel(true);
        });
        apply.addActionListener(e -> applyOutcome());
        body.add(actions, BorderLayout.CENTER);
        offline.add(body);
        top.add(offline);
        root.add(top, BorderLayout.NORTH);
        report.setEditable(false);
        report.setBackground(EcoStudio.BACK);
        report.setForeground(EcoStudio.TEXT);
        report.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        report.setMargin(new Insets(10, 10, 10, 10));
        root.add(new JScrollPane(report), BorderLayout.CENTER);
        JPanel files = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        for (JButton b : List.of(save, load, reset)) {
            style(b);
            files.add(b);
        }
        save.addActionListener(e -> savePolicy());
        load.addActionListener(e -> loadPolicy());
        reset.addActionListener(e -> resetPolicy());
        root.add(files, BorderLayout.SOUTH);
        return root;
    }

    static void style(JButton button) {
        button.setBackground(new Color(46, 59, 76));
        button.setForeground(EcoStudio.TEXT);
        button.setFocusPainted(false);
    }

    JPanel footer() {
        JPanel p = EcoStudio.panel(new BorderLayout(8, 0));
        p.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        p.add(status, BorderLayout.CENTER);
        progress.setStringPainted(true);
        progress.setPreferredSize(new Dimension(180, 20));
        p.add(progress, BorderLayout.EAST);
        return p;
    }

    JComponent help() {
        JTextArea text = new JTextArea();
        text.setEditable(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setBackground(EcoStudio.PANEL);
        text.setForeground(EcoStudio.TEXT);
        text.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        text.setMargin(new Insets(20, 20, 20, 20));
        text.setText("学習の仕組み\n\n"
                + "草食者と捕食者は別々の Q テーブルを共有します。餌や獲物の方向、脅威の方向、"
                + "エネルギーの区分を状態として使い、8方向から移動を選びます。\n\n"
                + "6ステップごとに行動を選び、エネルギーの変化と対象への接近を報酬に反映します。"
                + "死亡時には負の報酬を与えます。未学習の状態では簡単な移動規則を使います。\n\n"
                + "オフライン学習は別の世界で実行します。完了後に学習結果を適用すると現在の世界に反映されます。"
                + "比較は固定した方策と従来の移動を同じ初期シードで試します。\n\n"
                + "評価値は生存個体数の時間平均です。環境や乱数によって結果は変わります。"
                + "この学習は最適解を保証しません。方策ファイルはローカルに保存できます。");
        return new JScrollPane(text);
    }

    void refreshStats() {
        EcoBrain h = studio.world.herbBrain;
        EcoBrain p = studio.world.predBrain;
        herbStatus.setText("草食  更新 " + h.updates + "  状態 " + h.coveredStates()
                + "/" + EcoBrain.STATES + "  探索 " + percent(h.exploration()));
        predStatus.setText("捕食  更新 " + p.updates + "  状態 " + p.coveredStates()
                + "/" + EcoBrain.STATES + "  探索 " + percent(p.exploration()));
    }

    static String percent(double value) {
        return String.format(Locale.ROOT, "%.0f%%", value * 100);
    }

    void append(String text) {
        report.append(text + "\n");
        report.setCaretPosition(report.getDocument().getLength());
    }

    void setBusy(boolean busy) {
        train.setEnabled(!busy);
        evaluate.setEnabled(!busy);
        cancel.setEnabled(busy);
        apply.setEnabled(!busy && pending != null);
        load.setEnabled(!busy);
        reset.setEnabled(!busy);
    }

    void run(boolean evaluation) {
        if (worker != null) return;
        long firstSeed;
        int count;
        int steps;
        try {
            episodes.commitEdit();
            duration.commitEdit();
            firstSeed = Long.parseLong(seed.getText().trim());
            count = ((Number) episodes.getValue()).intValue();
            steps = ((Number) duration.getValue()).intValue();
            if (firstSeed > Long.MAX_VALUE - count) throw new NumberFormatException();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "数値欄を確認してください");
            return;
        }
        EcoBrain herb = studio.world.herbBrain.copy();
        EcoBrain pred = studio.world.predBrain.copy();
        pending = null;
        scores.clear();
        plot.repaint();
        report.setText("");
        append(evaluation ? "固定方策と従来移動の比較を開始" : "独立した世界で学習を開始");
        setBusy(true);
        progress.setValue(0);
        worker = new SwingWorker<Outcome, Integer>() {
            protected Outcome doInBackground() {
                Outcome result = new Outcome(herb, pred);
                for (int i = 0; i < count && !isCancelled(); i++) {
                    long s = firstSeed + i;
                    Score score = episode(s, steps, herb, pred, !evaluation, true);
                    if (score == null) break;
                    if (evaluation) {
                        Score baseline = episode(s, steps, herb, pred, false, false);
                        if (baseline == null) break;
                        score.baseline = baseline.total;
                    }
                    result.scores.add(score);
                    publish((i + 1) * 100 / count);
                }
                return result;
            }
            protected void process(List<Integer> values) {
                if (!values.isEmpty()) progress.setValue(values.get(values.size() - 1));
            }
            protected void done() {
                if (closed) return;
                try {
                    if (isCancelled()) {
                        status.setText("中止しました");
                        append("途中結果は破棄しました");
                    } else {
                        Outcome result = get();
                        scores.addAll(result.scores);
                        if (!evaluation) pending = result;
                        for (Score s : scores) {
                            append(String.format(Locale.ROOT,
                                    "Seed %d  草食 %.1f  捕食 %.1f  合計 %.1f",
                                    s.seed, s.herb, s.pred, s.total));
                            if (evaluation) append(String.format(Locale.ROOT,
                                    "  従来 %.1f  差 %+.1f", s.baseline, s.total - s.baseline));
                        }
                        append(evaluation ? "比較完了" : "学習完了。適用ボタンで現在の世界に反映します。");
                        progress.setValue(100);
                        status.setText("完了");
                    }
                } catch (Exception ex) {
                    status.setText("実験に失敗しました");
                    append(ex.toString());
                } finally {
                    worker = null;
                    setBusy(false);
                    plot.repaint();
                }
            }
        };
        worker.execute();
    }

    static class Score {
        final long seed;
        final double herb;
        final double pred;
        final double total;
        double baseline = Double.NaN;

        Score(long seed, double herb, double pred) {
            this.seed = seed;
            this.herb = herb;
            this.pred = pred;
            total = herb + pred;
        }
    }

    static class Outcome {
        final EcoBrain herb;
        final EcoBrain pred;
        final ArrayList<Score> scores = new ArrayList<>();

        Outcome(EcoBrain herb, EcoBrain pred) {
            this.herb = herb;
            this.pred = pred;
        }
    }

    static Score episode(long seed, int steps, EcoBrain herb, EcoBrain pred,
            boolean learn, boolean useBrain) {
        EcoStudio.World world = new EcoStudio.World();
        world.reset(seed);
        world.herbBrain = herb;
        world.predBrain = pred;
        world.learningEnabled = useBrain;
        world.trainingEnabled = learn;
        double h = 0;
        double p = 0;
        int samples = 0;
        for (int tick = 1; tick <= steps; tick++) {
            if (Thread.currentThread().isInterrupted()) return null;
            world.step();
            if (tick % 10 == 0 || tick == steps) {
                h += world.count(false);
                p += world.count(true);
                samples++;
            }
        }
        return new Score(seed, h / samples, p / samples);
    }

    void applyOutcome() {
        if (pending == null) return;
        studio.world.herbBrain = pending.herb.copy();
        studio.world.predBrain = pending.pred.copy();
        studio.world.learningEnabled = true;
        studio.world.clearLearningMemory();
        enabled.setSelected(true);
        studio.event("オフライン学習の方策を適用しました");
        status.setText("学習結果を適用しました");
        append("現在の世界に方策を適用しました");
        refreshStats();
    }

    void savePolicy() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Eco Q policy", "qbrain"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.toString().endsWith(".qbrain")) path = Paths.get(path + ".qbrain");
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this, "上書きしますか？",
                "方策保存", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                Files.newOutputStream(path)))) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(EcoBrain.STATES);
            out.writeInt(EcoBrain.ACTIONS);
            studio.world.herbBrain.write(out);
            studio.world.predBrain.write(out);
            status.setText("方策を保存しました");
        } catch (IOException ex) {
            fileError(ex);
        }
    }

    void loadPolicy() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("Eco Q policy", "qbrain"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(chooser.getSelectedFile().toPath())))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION
                    || in.readInt() != EcoBrain.STATES || in.readInt() != EcoBrain.ACTIONS) {
                throw new IOException("対応していない方策形式です");
            }
            EcoBrain herb = EcoBrain.read(in);
            EcoBrain pred = EcoBrain.read(in);
            studio.world.herbBrain = herb;
            studio.world.predBrain = pred;
            studio.world.clearLearningMemory();
            status.setText("方策を読み込みました");
            studio.event("方策を読み込みました");
            refreshStats();
        } catch (IOException | RuntimeException ex) {
            fileError(ex);
        }
    }

    void fileError(Exception ex) {
        JOptionPane.showMessageDialog(this, ex.getMessage(), "方策ファイル", JOptionPane.ERROR_MESSAGE);
    }

    void resetPolicy() {
        int answer = JOptionPane.showConfirmDialog(this, "現在の学習結果を初期化しますか？",
                "学習の初期化", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        studio.world.herbBrain = new EcoBrain();
        studio.world.predBrain = new EcoBrain();
        studio.world.clearLearningMemory();
        studio.saveCheckpoint(true);
        pending = null;
        scores.clear();
        apply.setEnabled(false);
        studio.event("学習方策を初期化しました");
        status.setText("学習を初期化しました");
        refreshStats();
        plot.repaint();
    }

    class LearningPlot extends JPanel {
        LearningPlot() {
            setBackground(EcoStudio.BACK);
            setPreferredSize(new Dimension(700, 400));
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
            g.setColor(EcoStudio.TEXT);
            g.drawString("反復ごとの平均生存個体数", 18, 28);
            if (scores.isEmpty()) {
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
                g.setColor(EcoStudio.MUTED);
                g.drawString("学習または比較を実行すると表示されます", 20, 62);
                g.dispose();
                return;
            }
            int x = 60;
            int y = 48;
            int w = Math.max(1, getWidth() - 90);
            int h = Math.max(1, getHeight() - 105);
            double max = 10;
            for (Score score : scores) {
                max = Math.max(max, Math.max(score.herb, score.pred));
                if (Double.isFinite(score.baseline)) max = Math.max(max, score.baseline);
            }
            max = Math.ceil(max / 10) * 10;
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            for (int i = 0; i <= 5; i++) {
                int py = y + h - h * i / 5;
                g.setColor(new Color(50, 62, 78));
                g.drawLine(x, py, x + w, py);
                g.setColor(EcoStudio.MUTED);
                g.drawString(Integer.toString((int) (max * i / 5)), 8, py + 4);
            }
            drawLine(g, 0, EcoStudio.GREEN, x, y, w, h, max);
            drawLine(g, 1, EcoStudio.RED, x, y, w, h, max);
            drawLine(g, 2, EcoStudio.BLUE, x, y, w, h, max);
            g.setColor(EcoStudio.GREEN);
            g.drawString("草食", 20, getHeight() - 16);
            g.setColor(EcoStudio.RED);
            g.drawString("捕食", 100, getHeight() - 16);
            g.setColor(EcoStudio.BLUE);
            g.drawString("従来 合計", 180, getHeight() - 16);
            g.dispose();
        }

        void drawLine(Graphics2D g, int series, Color color, int x, int y,
                int w, int h, double max) {
            Path2D line = new Path2D.Double();
            boolean first = true;
            g.setColor(color);
            g.setStroke(new BasicStroke(2));
            for (int i = 0; i < scores.size(); i++) {
                Score score = scores.get(i);
                double value = series == 0 ? score.herb : series == 1 ? score.pred : score.baseline;
                if (!Double.isFinite(value)) continue;
                double px = x + w * i / (double) Math.max(1, scores.size() - 1);
                double py = y + h - h * value / max;
                if (first) line.moveTo(px, py);
                else line.lineTo(px, py);
                first = false;
                g.fill(new Ellipse2D.Double(px - 3, py - 3, 6, 6));
                g.drawString(Integer.toString(i + 1), (int) px - 3, y + h + 18);
            }
            g.draw(line);
        }
    }
}

class EcoGenerationLog {
    static class Entry {
        final int generation;
        final int ticks;
        final double herb;
        final double pred;
        final double food;
        final double herbEnergy;
        final double predEnergy;
        final long updates;

        Entry(int generation, int ticks, double herb, double pred, double food,
                double herbEnergy, double predEnergy, long updates) {
            this.generation = generation;
            this.ticks = ticks;
            this.herb = herb;
            this.pred = pred;
            this.food = food;
            this.herbEnergy = herbEnergy;
            this.predEnergy = predEnergy;
            this.updates = updates;
        }
    }

    final ArrayDeque<Entry> entries = new ArrayDeque<>();
    int samples;
    int ticks;
    double herb;
    double pred;
    double food;
    double herbEnergy;
    double predEnergy;
    long initialUpdates;

    void sample(EcoStudio.World world) {
        if (world.tick % 10 != 0) return;
        if (samples == 0) initialUpdates = world.herbBrain.updates + world.predBrain.updates;
        int h = 0;
        int p = 0;
        double he = 0;
        double pe = 0;
        for (EcoStudio.Agent a : world.agents) {
            if (a.predator) {
                p++;
                pe += a.energy;
            } else {
                h++;
                he += a.energy;
            }
        }
        samples++;
        ticks = world.tick;
        herb += h;
        pred += p;
        food += world.foodCount();
        herbEnergy += h == 0 ? 0 : he / h;
        predEnergy += p == 0 ? 0 : pe / p;
    }

    void finish(int generation, EcoStudio.World world) {
        if (samples == 0) return;
        long updates = world.herbBrain.updates + world.predBrain.updates - initialUpdates;
        entries.addLast(new Entry(generation, ticks, herb / samples, pred / samples,
                food / samples, herbEnergy / samples, predEnergy / samples, Math.max(0, updates)));
        while (entries.size() > 300) entries.removeFirst();
        samples = 0;
        ticks = 0;
        herb = 0;
        pred = 0;
        food = 0;
        herbEnergy = 0;
        predEnergy = 0;
    }
}

class EcoEvolutionDashboard extends JFrame {
    final EcoStudio studio;
    final JTabbedPane tabs = new JTabbedPane();
    final HistoryPlot history = new HistoryPlot();
    final JTextArea journal = new JTextArea(12, 50);
    final JLabel status = EcoStudio.label("世代の記録を表示します");
    final JLabel championInfo = EcoStudio.label("基準方策なし");
    final JProgressBar progress = new JProgressBar(0, 100);
    final JCheckBox automatic = new JCheckBox("自動比較");
    final JSpinner interval = new JSpinner(new SpinnerNumberModel(3, 1, 50, 1));
    final JSpinner seeds = new JSpinner(new SpinnerNumberModel(3, 1, 10, 1));
    final JSpinner duration = new JSpinner(new SpinnerNumberModel(400, 60, 3000, 60));
    final JTextField seed = new JTextField("9000", 10);
    final JButton compare = new JButton("現在の方策を比較");
    final JButton cancel = new JButton("中止");
    final JButton promote = new JButton("候補を基準に保存");
    final JButton deploy = new JButton("基準を個体群に適用");
    final JButton export = new JButton("世代記録をCSV出力");
    final JComboBox<String> metric = new JComboBox<>(new String[] {
            "平均個体数", "平均エネルギー", "学習更新回数", "平均餌数"
    });
    final javax.swing.Timer repaintTimer;
    SwingWorker<Comparison, Integer> worker;
    EcoBrain championHerb;
    EcoBrain championPred;
    EcoBrain candidateHerb;
    EcoBrain candidatePred;
    Comparison last;
    double championScore = Double.NaN;
    int completed;
    boolean closed;

    EcoEvolutionDashboard(EcoStudio studio) {
        super("Eco Evolution | 世代分析");
        this.studio = studio;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(760, 520));
        setSize(1040, 700);
        getContentPane().setBackground(EcoStudio.BACK);
        setLayout(new BorderLayout(8, 8));
        add(header(), BorderLayout.NORTH);
        tabs.addTab("世代の推移", historyPage());
        tabs.addTab("方策の比較", comparisonPage());
        tabs.addTab("記録", journalPage());
        add(tabs, BorderLayout.CENTER);
        JPanel foot = EcoStudio.panel(new BorderLayout(8, 0));
        foot.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        foot.add(status, BorderLayout.CENTER);
        foot.add(progress, BorderLayout.EAST);
        progress.setPreferredSize(new Dimension(170, 20));
        progress.setStringPainted(true);
        add(foot, BorderLayout.SOUTH);
        cancel.setEnabled(false);
        promote.setEnabled(false);
        deploy.setEnabled(false);
        compare.addActionListener(e -> compareNow());
        cancel.addActionListener(e -> { if (worker != null) worker.cancel(true); });
        promote.addActionListener(e -> promoteCandidate());
        deploy.addActionListener(e -> deployChampion());
        export.addActionListener(e -> exportHistory());
        metric.addActionListener(e -> history.repaint());
        loadChampion();
        repaintTimer = new javax.swing.Timer(1000, e -> {
            if (!studio.isDisplayable()) dispose();
            else history.repaint();
        });
        repaintTimer.start();
        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                closed = true;
                repaintTimer.stop();
                if (worker != null) worker.cancel(true);
            }
        });
        setLocationRelativeTo(studio);
    }

    JPanel header() {
        JPanel p = EcoStudio.panel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel title = EcoStudio.label("ECO EVOLUTION");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 22f));
        title.setForeground(EcoStudio.GREEN);
        p.add(title, BorderLayout.WEST);
        p.add(EcoStudio.label("世代の記録と方策評価"), BorderLayout.EAST);
        return p;
    }

    JPanel historyPage() {
        JPanel p = EcoStudio.panel(new BorderLayout(8, 8));
        JPanel tools = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        tools.add(EcoStudio.label("表示項目"));
        tools.add(metric);
        tools.add(export);
        p.add(tools, BorderLayout.NORTH);
        p.add(history, BorderLayout.CENTER);
        return p;
    }

    JPanel comparisonPage() {
        JPanel p = EcoStudio.panel(new BorderLayout(8, 8));
        p.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = EcoStudio.panel(new GridLayout(0, 1, 6, 6));
        JPanel settings = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        settings.add(EcoStudio.label("比較シード数"));
        settings.add(seeds);
        settings.add(EcoStudio.label("Tick"));
        settings.add(duration);
        settings.add(EcoStudio.label("開始シード"));
        settings.add(seed);
        top.add(settings);
        JPanel auto = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        EcoStudio.styleCheck(automatic, false);
        auto.add(automatic);
        auto.add(EcoStudio.label("世代ごとに"));
        auto.add(interval);
        auto.add(EcoStudio.label("回ごとに比較"));
        top.add(auto);
        JPanel buttons = EcoStudio.panel(new FlowLayout(FlowLayout.LEFT));
        for (JButton b : List.of(compare, cancel, promote, deploy)) {
            EcoBrainConsole.style(b);
            buttons.add(b);
        }
        top.add(buttons);
        top.add(championInfo);
        p.add(top, BorderLayout.NORTH);
        JTextArea explanation = new JTextArea(
                "候補と基準を同じ初期シードで実行します。\n"
                + "基準がない場合は従来の移動と比較します。\n"
                + "評価値は草食者と捕食者の平均生存数の合計です。\n"
                + "自動比較は分析画面を開いている間に実行します。");
        explanation.setEditable(false);
        explanation.setBackground(EcoStudio.BACK);
        explanation.setForeground(EcoStudio.TEXT);
        explanation.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 16));
        explanation.setMargin(new Insets(18, 18, 18, 18));
        p.add(explanation, BorderLayout.CENTER);
        return p;
    }

    JPanel journalPage() {
        JPanel p = EcoStudio.panel(new BorderLayout());
        journal.setEditable(false);
        journal.setBackground(EcoStudio.BACK);
        journal.setForeground(EcoStudio.TEXT);
        journal.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        journal.setMargin(new Insets(12, 12, 12, 12));
        p.add(new JScrollPane(journal));
        return p;
    }

    void onGeneration() {
        completed++;
        history.repaint();
        if (automatic.isSelected() && completed % ((Number) interval.getValue()).intValue() == 0
                && worker == null) compareNow();
    }

    void log(String message) {
        journal.append(message + "\n");
        journal.setCaretPosition(journal.getDocument().getLength());
        status.setText(message);
    }

    static class Comparison {
        final EcoBrain herb;
        final EcoBrain pred;
        final long firstSeed;
        final double[] candidate;
        final double[] reference;

        Comparison(EcoBrain herb, EcoBrain pred, long firstSeed, int count) {
            this.herb = herb;
            this.pred = pred;
            this.firstSeed = firstSeed;
            candidate = new double[count];
            reference = new double[count];
        }

        double average(double[] values) {
            double sum = 0;
            for (double value : values) sum += value;
            return sum / values.length;
        }

        double difference() {
            return average(candidate) - average(reference);
        }
    }

    void compareNow() {
        if (worker != null) return;
        int count;
        int steps;
        long first;
        try {
            seeds.commitEdit();
            duration.commitEdit();
            count = ((Number) seeds.getValue()).intValue();
            steps = ((Number) duration.getValue()).intValue();
            first = Long.parseLong(seed.getText().trim());
            if (first > Long.MAX_VALUE - count) throw new NumberFormatException();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "比較条件の数値を確認してください");
            return;
        }
        EcoBrain h = studio.world.herbBrain.copy();
        EcoBrain p = studio.world.predBrain.copy();
        EcoBrain referenceH = championHerb == null ? new EcoBrain() : championHerb.copy();
        EcoBrain referenceP = championPred == null ? new EcoBrain() : championPred.copy();
        boolean hasChampion = championHerb != null;
        compare.setEnabled(false);
        cancel.setEnabled(true);
        promote.setEnabled(false);
        deploy.setEnabled(false);
        progress.setValue(0);
        status.setText("方策を比較中");
        worker = new SwingWorker<Comparison, Integer>() {
            protected Comparison doInBackground() {
                Comparison result = new Comparison(h, p, first, count);
                for (int i = 0; i < count; i++) {
                    if (isCancelled()) return null;
                    long s = first + i;
                    EcoBrainConsole.Score candidate = EcoBrainConsole.episode(
                            s, steps, h, p, false, true);
                    if (candidate == null || isCancelled()) return null;
                    EcoBrainConsole.Score reference = EcoBrainConsole.episode(
                            s, steps, referenceH, referenceP, false, hasChampion);
                    if (reference == null || isCancelled()) return null;
                    result.candidate[i] = candidate.total;
                    result.reference[i] = reference.total;
                    publish((i + 1) * 100 / count);
                }
                return result;
            }

            protected void process(List<Integer> values) {
                if (!values.isEmpty()) progress.setValue(values.get(values.size() - 1));
            }

            protected void done() {
                if (closed) return;
                try {
                    if (isCancelled()) {
                        status.setText("比較を中止しました");
                    } else {
                        Comparison result = get();
                        if (result != null) {
                            last = result;
                            candidateHerb = result.herb;
                            candidatePred = result.pred;
                            log(String.format(Locale.ROOT, "候補 %.2f  基準 %.2f  差 %+.2f",
                                    result.average(result.candidate), result.average(result.reference),
                                    result.difference()));
                            for (int i = 0; i < result.candidate.length; i++) {
                                log(String.format(Locale.ROOT, "  Seed %d  %.2f / %.2f",
                                        result.firstSeed + i, result.candidate[i], result.reference[i]));
                            }
                            promote.setEnabled(result.difference() > 0);
                            progress.setValue(100);
                        }
                    }
                } catch (Exception ex) {
                    log("比較に失敗: " + ex.getMessage());
                } finally {
                    worker = null;
                    compare.setEnabled(true);
                    cancel.setEnabled(false);
                    deploy.setEnabled(championHerb != null);
                }
            }
        };
        worker.execute();
    }

    Path championPath() {
        return studio.checkpointPath().resolveSibling("eco-champion.qbrain");
    }

    void loadChampion() {
        Path path = championPath();
        if (!Files.isRegularFile(path)) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(path)))) {
            if (in.readInt() != EcoBrainConsole.MAGIC || in.readInt() != EcoBrainConsole.VERSION
                    || in.readInt() != EcoBrain.STATES || in.readInt() != EcoBrain.ACTIONS) {
                throw new IOException("形式が一致しません");
            }
            EcoBrain h = EcoBrain.read(in);
            EcoBrain p = EcoBrain.read(in);
            championHerb = h;
            championPred = p;
            championInfo.setText("保存済みの基準方策を使用");
            deploy.setEnabled(true);
        } catch (IOException ex) {
            championInfo.setText("基準方策を読み込めませんでした");
        }
    }

    void promoteCandidate() {
        if (last == null || candidateHerb == null || worker != null) return;
        if (last.difference() <= 0) return;
        Path path = championPath();
        Path temporary = null;
        try {
            temporary = Files.createTempFile(path.getParent(), "eco-champion-", ".tmp");
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    Files.newOutputStream(temporary)))) {
                out.writeInt(EcoBrainConsole.MAGIC);
                out.writeInt(EcoBrainConsole.VERSION);
                out.writeInt(EcoBrain.STATES);
                out.writeInt(EcoBrain.ACTIONS);
                candidateHerb.write(out);
                candidatePred.write(out);
            }
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            championHerb = candidateHerb.copy();
            championPred = candidatePred.copy();
            championScore = last.average(last.candidate);
            championInfo.setText(String.format(Locale.ROOT, "基準を保存しました  %.2f", championScore));
            deploy.setEnabled(true);
            promote.setEnabled(false);
            log("比較した候補を基準方策として保存しました");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); } catch (IOException ignored) { }
            }
        }
    }

    void deployChampion() {
        if (championHerb == null || worker != null) return;
        int answer = JOptionPane.showConfirmDialog(this, "基準方策を現在の個体群に適用しますか？",
                "方策の適用", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        studio.world.herbBrain = championHerb.copy();
        studio.world.predBrain = championPred.copy();
        studio.world.learningEnabled = true;
        studio.world.clearLearningMemory();
        studio.saveCheckpoint(true);
        studio.event("基準方策を適用しました");
        log("基準方策を現在の個体群に適用しました");
    }

    void exportHistory() {
        if (studio.generationLog.entries.isEmpty()) {
            JOptionPane.showMessageDialog(this, "完了した世代の記録がありません");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CSV", "csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = Paths.get(path + ".csv");
        }
        if (Files.exists(path) && JOptionPane.showConfirmDialog(this, "上書きしますか？",
                "CSV出力", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
        try (BufferedWriter out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            out.write("generation,ticks,herb,pred,food,herb_energy,pred_energy,updates");
            out.newLine();
            for (EcoGenerationLog.Entry e : studio.generationLog.entries) {
                out.write(String.format(Locale.ROOT, "%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%d",
                        e.generation, e.ticks, e.herb, e.pred, e.food,
                        e.herbEnergy, e.predEnergy, e.updates));
                out.newLine();
            }
            log("世代記録をCSVに保存しました");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "保存エラー", JOptionPane.ERROR_MESSAGE);
        }
    }

    class HistoryPlot extends JPanel {
        int hovered = -1;
        int left = 60;
        int right = 24;

        HistoryPlot() {
            setBackground(EcoStudio.BACK);
            setPreferredSize(new Dimension(720, 420));
            addMouseMotionListener(new MouseMotionAdapter() {
                public void mouseMoved(MouseEvent e) {
                    int size = studio.generationLog.entries.size();
                    int width = Math.max(1, getWidth() - left - right);
                    int index = (int) Math.round((e.getX() - left) * (size - 1.0) / width);
                    hovered = size == 0 ? -1 : Math.max(0, Math.min(size - 1, index));
                    repaint();
                }
            });
            addMouseListener(new MouseAdapter() {
                public void mouseExited(MouseEvent e) {
                    hovered = -1;
                    repaint();
                }
            });
        }

        double value(EcoGenerationLog.Entry e, int series) {
            switch (metric.getSelectedIndex()) {
                case 1: return series == 0 ? e.herbEnergy : e.predEnergy;
                case 2: return e.updates;
                case 3: return e.food;
                default: return series == 0 ? e.herb : e.pred;
            }
        }

        int seriesCount() {
            return metric.getSelectedIndex() >= 2 ? 1 : 2;
        }

        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            ArrayList<EcoGenerationLog.Entry> entries = new ArrayList<>(studio.generationLog.entries);
            g.setColor(EcoStudio.TEXT);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
            g.drawString(metric.getSelectedItem().toString(), 18, 26);
            if (entries.isEmpty()) {
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
                g.setColor(EcoStudio.MUTED);
                g.drawString("世代が完了すると記録が表示されます", 20, 60);
                g.dispose();
                return;
            }
            int top = 48;
            int width = Math.max(1, getWidth() - left - right);
            int height = Math.max(1, getHeight() - top - 55);
            double max = 1;
            for (EcoGenerationLog.Entry e : entries) {
                for (int s = 0; s < seriesCount(); s++) max = Math.max(max, value(e, s));
            }
            max = Math.ceil(max * 1.1);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
            for (int i = 0; i <= 5; i++) {
                int y = top + height - height * i / 5;
                g.setColor(new Color(50, 62, 78));
                g.drawLine(left, y, left + width, y);
                g.setColor(EcoStudio.MUTED);
                g.drawString(String.format(Locale.ROOT, "%.0f", max * i / 5), 4, y + 4);
            }
            for (int s = 0; s < seriesCount(); s++) {
                Color color = s == 0 ? EcoStudio.GREEN : EcoStudio.RED;
                g.setColor(color);
                g.setStroke(new BasicStroke(2));
                Path2D path = new Path2D.Double();
                for (int i = 0; i < entries.size(); i++) {
                    double x = left + width * i / (double) Math.max(1, entries.size() - 1);
                    double y = top + height - height * value(entries.get(i), s) / max;
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                    if (entries.size() < 80) g.fill(new Ellipse2D.Double(x - 2, y - 2, 4, 4));
                }
                g.draw(path);
            }
            g.setColor(EcoStudio.MUTED);
            g.drawString("世代 " + entries.get(0).generation, left, top + height + 18);
            g.drawString(Integer.toString(entries.get(entries.size() - 1).generation),
                    left + width - 24, top + height + 18);
            if (hovered >= 0 && hovered < entries.size()) {
                EcoGenerationLog.Entry entry = entries.get(hovered);
                int x = left + width * hovered / Math.max(1, entries.size() - 1);
                g.setColor(EcoStudio.BLUE);
                g.drawLine(x, top, x, top + height);
                String text = "世代 " + entry.generation + "  "
                        + String.format(Locale.ROOT, "%.1f", value(entry, 0));
                if (seriesCount() == 2) {
                    text += " / " + String.format(Locale.ROOT, "%.1f", value(entry, 1));
                }
                g.setColor(EcoStudio.PANEL);
                int boxWidth = g.getFontMetrics().stringWidth(text) + 16;
                int boxX = Math.max(0, Math.min(x + 8, getWidth() - boxWidth));
                g.fillRoundRect(boxX, top + 4, boxWidth, 23, 6, 6);
                g.setColor(EcoStudio.TEXT);
                g.drawString(text, boxX + 8, top + 19);
            }
            g.dispose();
        }
    }
}
