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
        panel.add(openExternal, BorderLayout.NORTH);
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
