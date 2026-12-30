package marketcard.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.AbstractDocument;

/** Giao dien chinh cua phan mem may tram sieu thi. */
public class MainFrame extends JFrame {

    private final SmartCardWork card = new SmartCardWork();
    private final Database db;
    private final Accounts accounts;
    private final Accounts.Session session;
    private final Runnable onLogout;
    private TrayIcon trayIcon;

    // ---- trang thai ----
    private CardStatus status;
    private PublicKey cardPub;
    private boolean authentic;
    private boolean loggedIn;
    private byte[] issuePhoto;

    // ---- header ----
    private final JComboBox<String> cbReader = new JComboBox<>();
    private final JButton btnConnect = Ui.button("Kết nối", Ui.ACCENT);
    private final JLabel chipConn = Ui.chip("○ Chưa kết nối", Ui.GRAY);
    private final JLabel chipCard = Ui.chip("Thẻ: —", Ui.GRAY);
    private final JLabel chipRsa = Ui.chip("Xác thực: —", Ui.GRAY);
    private final JLabel chipPin = Ui.chip("PIN: —", Ui.GRAY);
    private final JLabel chipLock = Ui.chip("", Ui.DANGER);
    private final JLabel lblBusy = new JLabel(" ");

    // ---- phat hanh ----
    private final JTextField isCode = Ui.field(22);
    private final JTextField isName = Ui.field(22);
    private final JTextField isDob = Ui.field(22);
    private final JTextField isPhone = Ui.field(22);
    private final JTextField isAddress = Ui.field(22);
    private final JLabel isPhotoBox = Ui.photoBox(120, 150);

    // ---- yeu cau tao the tu backend (ApiServer) ----
    private final CardRequests cardRequests;
    private final DefaultTableModel requestModel = readOnlyModel("Mã yêu cầu", "Mã KH", "Họ tên", "Số điện thoại",
            "Ngày sinh", "Ảnh", "Gửi lúc");
    private final JTable requestTable = new JTable(requestModel);
    private final List<CardRequests.Request> pendingRequests = new ArrayList<>();
    private final JLabel isRequestLabel = new JLabel(" ");
    private final JLabel requestCount = new JLabel(" ");
    /** Yeu cau dang duoc nap vao form phat hanh (null = phat hanh truc tiep tai quay). */
    private CardRequests.Request issueRequest;

    // ---- tai khoan ----
    private final JLabel acPhoto = Ui.photoBox(150, 190);
    private final JLabel acName = new JLabel("Chưa đăng nhập", SwingConstants.CENTER);
    private final JLabel acBalance = new JLabel("—", SwingConstants.CENTER);
    private final JTextField acCode = Ui.field(22);
    private final JTextField acFullName = Ui.field(22);
    private final JTextField acDob = Ui.field(22);
    private final JTextField acPhone = Ui.field(22);
    private final JTextField acAddress = Ui.field(22);
    private final JButton btnLogin = Ui.button("Đăng nhập bằng PIN", Ui.PRIMARY);
    private final JButton btnLogout = Ui.button("Đăng xuất", Ui.GRAY);
    private final JButton btnSaveInfo = Ui.button("Lưu thông tin", Ui.PRIMARY);
    private final JButton btnChangePhoto = Ui.button("Đổi ảnh", Ui.INFO);
    private final JButton btnChangePin = Ui.button("Đổi mã PIN", Ui.ACCENT);

    // ---- thanh toan ----
    private final DefaultTableModel productModel = readOnlyModel("Mã", "Tên sản phẩm", "Đơn giá", "Tồn kho");
    private final JTable productTable = new JTable(productModel);
    private final DefaultTableModel cartModel = readOnlyModel("Sản phẩm", "SL", "Đơn giá", "Thành tiền");
    private final JTable cartTable = new JTable(cartModel);
    private final JSpinner spQty = new JSpinner(new SpinnerNumberModel(1, 1, 99, 1));
    private final JLabel lblTotal = new JLabel("0 đ");
    private final List<Database.Product> products = new ArrayList<>();
    private final List<Database.CartItem> cart = new ArrayList<>();

    // ---- nap tien ----
    private final JTextField tfTopUp = Ui.field(16);

    // ---- lich su ----
    private final DefaultTableModel txModel = readOnlyModel("#", "Thời gian", "Loại", "Số tiền", "Số dư sau",
            "Trạng thái", "Xác thực", "Ghi chú");
    private final DefaultTableModel notiModel = readOnlyModel("Thời gian", "Tiêu đề", "Nội dung");

    // ---- quan tri (admin) ----
    private final JLabel adminCardInfo = new JLabel();
    private final JButton btnUnlock = Ui.button("Mở khóa thẻ", Ui.DANGER);
    private final JButton btnResetPin = Ui.button("Đặt lại PIN", Ui.ACCENT);
    private final DefaultTableModel accountModel = readOnlyModel("Tên đăng nhập", "Họ tên", "Vai trò", "Ngày tạo");
    private final DefaultTableModel auditModel = readOnlyModel("Thời gian", "Tài khoản", "Thao tác", "Mã thẻ",
            "Chi tiết");

    // ---- nhat ky APDU ----
    private final JTextArea logArea = new JTextArea();

    private record ConnectResult(CardStatus status, PublicKey pub, boolean authentic) { }

    private record LoginResult(CardInfo info, byte[] photo, long balance, CardStatus status) { }

    private record PayOutcome(TxReceipt receipt, boolean declined, long balance, CardStatus status) { }

    public MainFrame(Database db, Accounts accounts, Accounts.Session session, Runnable onLogout) {
        super("MarketCard – Thẻ thanh toán siêu thị (Smart Card) – " + session.role.label + ": " + session.username);
        this.db = db;
        this.accounts = accounts;
        this.session = session;
        this.onLogout = onLogout;
        this.cardRequests = openCardRequests(db);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                card.disconnect();
                db.close();
                if (trayIcon != null) {
                    SystemTray.getSystemTray().remove(trayIcon);
                }
                dispose();
                System.exit(0);
            }
        });

        card.setLogger(this::log);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Ui.BG);
        root.add(buildHeader(), BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(Ui.FONT_BOLD);
        // Phan quyen: tab Phat hanh the va Quan tri chi danh cho admin
        if (session.isAdmin()) {
            tabs.addTab("  Phát hành thẻ  ", wrap(buildIssueTab()));
        }
        tabs.addTab("  Tài khoản chủ thẻ  ", wrap(buildAccountTab()));
        tabs.addTab("  Thanh toán  ", wrap(buildPosTab()));
        tabs.addTab("  Nạp tiền  ", wrap(buildTopUpTab()));
        tabs.addTab("  Lịch sử & Thông báo  ", wrap(buildHistoryTab()));
        if (session.isAdmin()) {
            tabs.addTab("  Quản trị  ", wrap(buildAdminTab()));
        }

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tabs, buildLogPanel());
        split.setResizeWeight(0.8);
        split.setBorder(null);
        split.setDividerSize(6);
        root.add(split, BorderLayout.CENTER);

        setContentPane(root);
        setSize(1200, 820);
        setMinimumSize(new Dimension(1050, 700));
        setLocationRelativeTo(null);

        setupTray();
        refreshReaders();
        loadProducts();
        setAccountEditable(false);
        updateChips();
        log("Đăng nhập: " + session.username + " (" + session.role.label + ")");
    }

    /** Dang xuat tai khoan phan mem: ngat the, dong cua so, quay lai man hinh dang nhap. */
    private void logoutApp() {
        if (JOptionPane.showConfirmDialog(this, "Đăng xuất tài khoản " + session.username + "?", "Đăng xuất",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) {
            return;
        }
        accounts.audit(session.username, "LOGOUT", null, "Đăng xuất");
        card.disconnect();
        if (trayIcon != null) {
            SystemTray.getSystemTray().remove(trayIcon);
        }
        dispose();
        SwingUtilities.invokeLater(onLogout);
    }

    // =====================================================================
    //  HEADER
    // =====================================================================
    private JComponent buildHeader() {
        JPanel header = Ui.gradient(Ui.PRIMARY_DARK, Ui.PRIMARY);
        header.setLayout(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(14, 20, 14, 20));

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel t1 = new JLabel("MARKETCARD");
        t1.setFont(new Font("Segoe UI", Font.BOLD, 24));
        t1.setForeground(Color.WHITE);
        JLabel t2 = new JLabel("Thẻ thanh toán siêu thị");
        t2.setFont(Ui.FONT);
        t2.setForeground(new Color(0xD1FAE5));
        titles.add(t1);
        titles.add(t2);
        header.add(titles, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        right.setOpaque(false);
        JLabel lr = new JLabel("Đầu đọc:");
        lr.setForeground(Color.WHITE);
        lr.setFont(Ui.FONT);
        cbReader.setFont(Ui.FONT);
        cbReader.setPreferredSize(new Dimension(260, 32));
        JButton btnRefresh = Ui.button("Làm mới", Ui.PRIMARY_DARK);
        btnRefresh.setToolTipText("Làm mới danh sách đầu đọc");
        btnRefresh.addActionListener(e -> refreshReaders());
        btnConnect.addActionListener(e -> toggleConnect());
        right.add(lr);
        right.add(cbReader);
        right.add(btnRefresh);
        right.add(btnConnect);
        header.add(right, BorderLayout.EAST);

        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBackground(Color.WHITE);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Ui.BORDER));
        lblBusy.setFont(Ui.FONT);
        lblBusy.setForeground(Ui.INFO);
        chipLock.setVisible(false);
        bar.add(chipConn);
        bar.add(chipCard);
        bar.add(chipRsa);
        bar.add(chipPin);
        bar.add(chipLock);
        bar.add(Box.createHorizontalStrut(12));
        bar.add(lblBusy);

        // Tai khoan dang nhap + vai tro (tu dong theo tai khoan)
        JPanel userBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        userBar.setBackground(Color.WHITE);
        JLabel chipUser = Ui.chip(session.role.label + ": " + session.username,
                session.isAdmin() ? Ui.DANGER : Ui.INFO);
        JButton btnPw = Ui.button("Đổi mật khẩu", Ui.GRAY);
        btnPw.addActionListener(e -> LoginDialog.askChange(this, accounts, session, null));
        JButton btnOut = Ui.button("Đăng xuất phần mềm", Ui.GRAY);
        btnOut.addActionListener(e -> logoutApp());
        userBar.add(chipUser);
        userBar.add(btnPw);
        userBar.add(btnOut);
        JPanel barRow = new JPanel(new BorderLayout());
        barRow.setBackground(Color.WHITE);
        barRow.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, Ui.BORDER));
        bar.setBorder(null);
        barRow.add(bar, BorderLayout.CENTER);
        barRow.add(userBar, BorderLayout.EAST);

        JPanel top = new JPanel(new BorderLayout());
        top.add(header, BorderLayout.NORTH);
        top.add(barRow, BorderLayout.SOUTH);
        return top;
    }

    // =====================================================================
    //  TAB 1: PHAT HANH THE
    // =====================================================================
    private JComponent buildIssueTab() {
        JPanel root = new ScrollablePanel(new BorderLayout(0, 12));
        root.setBackground(Ui.BG);
        root.add(buildIssueForm(), BorderLayout.NORTH);
        root.add(buildRequestPanel(), BorderLayout.CENTER);
        // Man hinh thap: cuon doc thay vi ep bang yeu cau mat chieu cao
        JScrollPane sp = new JScrollPane(root, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        sp.setBorder(null);
        sp.getViewport().setBackground(Ui.BG);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    /** Panel rong theo khung cuon, cao toi thieu bang kich thuoc uu tien (gian ra khi cua so lon). */
    private static final class ScrollablePanel extends JPanel implements javax.swing.Scrollable {
        ScrollablePanel(java.awt.LayoutManager lm) {
            super(lm);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int o, int d) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int o, int d) {
            return r.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }

    private JComponent buildIssueForm() {
        JPanel root = new JPanel(new GridBagLayout());
        root.setOpaque(false);

        JPanel left = Ui.card("Thông tin khách hàng");
        left.setLayout(new BorderLayout());
        JPanel form = Ui.form();
        Ui.addRow(form, 0, "Mã khách hàng", isCode);
        Ui.addRow(form, 1, "Họ và tên", isName);
        Ui.addRow(form, 2, "Ngày sinh (dd/MM/yyyy)", isDob);
        Ui.addRow(form, 3, "Số điện thoại", isPhone);
        Ui.addRow(form, 4, "Địa chỉ", isAddress);
        left.add(form, BorderLayout.NORTH);
        JLabel note = new JLabel("<html><div style='width:420px;color:#64748B'>"
                + "Thông tin cá nhân và ảnh của khách hàng được bảo mật trên thẻ và chỉ có thể xem "
                + "sau khi nhập đúng mã PIN.</div></html>");
        note.setFont(Ui.FONT);
        note.setBorder(BorderFactory.createEmptyBorder(14, 0, 0, 0));
        left.add(note, BorderLayout.CENTER);
        JButton btnClearReq = Ui.button("Xóa form", Ui.GRAY);
        btnClearReq.addActionListener(e -> clearIssueForm());
        isRequestLabel.setFont(Ui.FONT_BOLD);
        isRequestLabel.setForeground(Ui.INFO);
        JPanel reqRow = new JPanel(new BorderLayout(8, 0));
        reqRow.setOpaque(false);
        reqRow.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        reqRow.add(isRequestLabel, BorderLayout.CENTER);
        reqRow.add(btnClearReq, BorderLayout.EAST);
        left.add(reqRow, BorderLayout.SOUTH);

        JPanel right = Ui.card("Ảnh & mã PIN ban đầu");
        right.setLayout(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.insets = new Insets(4, 4, 4, 4);
        right.add(isPhotoBox, c);
        JButton btnPhoto = Ui.button("Chọn ảnh…", Ui.INFO);
        btnPhoto.addActionListener(e -> {
            byte[] p = choosePhoto();
            if (p != null) {
                issuePhoto = p;
                showPhoto(isPhotoBox, p, 120, 150);
            }
        });
        c.gridy = 1;
        right.add(btnPhoto, c);
        JLabel pinNote = new JLabel("<html><div style='width:230px;color:#64748B'>"
                + "Mã PIN ban đầu (" + PinGenerator.LENGTH + " số) được <b>sinh ngẫu nhiên tự động</b> "
                + "khi phát hành và chỉ hiển thị một lần cho chủ thẻ. Chủ thẻ có thể đổi PIN sau "
                + "ở tab Tài khoản chủ thẻ.</div></html>");
        pinNote.setFont(Ui.FONT);
        c.gridy = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        right.add(pinNote, c);
        JButton btnIssue = Ui.button("KHỞI TẠO / PHÁT HÀNH THẺ", Ui.PRIMARY);
        btnIssue.addActionListener(e -> issueCard());
        c.gridy = 3;
        c.insets = new Insets(14, 4, 4, 4);
        right.add(btnIssue, c);

        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.insets = new Insets(0, 0, 0, 16);
        g.weightx = 0.62;
        g.weighty = 1;
        root.add(left, g);
        g.gridx = 1;
        g.weightx = 0.38;
        g.insets = new Insets(0, 0, 0, 0);
        root.add(right, g);
        return root;
    }

    private void issueCard() {
        if (!session.isAdmin()) {
            error("Chỉ quản trị viên (admin) mới được phát hành thẻ.");
            return;
        }
        if (!requireConnected()) {
            return;
        }
        if (status != null && status.issued) {
            error("Thẻ này đã được phát hành (mã thẻ " + status.cardId + ").\nHãy dùng thẻ trắng khác.");
            return;
        }
        if (isCode.getText().isBlank() || isName.getText().isBlank()) {
            error("Vui lòng nhập Mã khách hàng và Họ tên.");
            return;
        }
        // PIN ban dau sinh ngau nhien (SecureRandom), khong luu o may tram
        String pin = PinGenerator.generate();
        CardInfo info = new CardInfo(isCode.getText(), isName.getText(), isDob.getText(), isPhone.getText(),
                isAddress.getText());
        try {
            info.toBytes();
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
            return;
        }
        byte[] photo = issuePhoto;
        CardRequests.Request req = issueRequest;
        runCard("Đang phát hành thẻ…", () -> {
            // Nap khoa cong khai admin vao the truoc -> sau nay chi admin mo khoa duoc the
            card.setAdminKey(accounts.adminPublicKey());
            String id = card.initCard(pin, info);
            accounts.audit(session.username, "ISSUE_CARD", id, "Phát hành thẻ cho " + info.fullName
                    + (req == null ? "" : " (yêu cầu online " + req.requestCode + ")"));
            if (photo != null) {
                card.uploadPhoto(photo);
            }
            PublicKey pub = card.getPublicKey();
            db.saveCustomer(id, info, pub);
            if (req != null && cardRequests != null) {
                try {
                    if (cardRequests.markIssued(req.id, id, session.username)) {
                        accounts.audit(session.username, "APPROVE_REQUEST", id,
                                "Hoàn tất yêu cầu " + req.requestCode + " – " + info.fullName);
                    }
                } catch (Exception ex) {
                    log("Không cập nhật được trạng thái yêu cầu " + req.requestCode + ".");
                }
            }
            boolean ok = card.authenticate(id, pub);
            card.logout();
            return new ConnectResult(card.getStatus(), pub, ok);
        }, r -> {
            status = r.status();
            cardPub = r.pub();
            authentic = r.authentic();
            loggedIn = false;
            updateChips();
            log("Phát hành thẻ thành công. Mã thẻ: " + status.cardId + " (PIN ban đầu sinh tự động)");
            PinDialog.showIssued(this, status.cardId, info.fullName, pin);
            notifyUser("Phát hành thẻ thành công",
                    "Khách hàng: " + info.fullName + "\nMã thẻ: " + status.cardId
                    + "\nMã PIN ban đầu đã được sinh tự động và giao cho chủ thẻ."
                    + "\nChủ thẻ nên đổi mã PIN ở tab Tài khoản chủ thẻ.", TrayIcon.MessageType.INFO, false);
            clearIssueForm();
            loadRequests();
        });
    }

    private void clearIssueForm() {
        for (JTextField f : new JTextField[]{isCode, isName, isDob, isPhone, isAddress}) {
            f.setText("");
        }
        issuePhoto = null;
        isPhotoBox.setIcon(null);
        isPhotoBox.setText("Chưa có ảnh");
        issueRequest = null;
        isRequestLabel.setText(" ");
        requestTable.clearSelection();
    }

    // ---------- Yeu cau tao the gui tu backend ----------

    private static CardRequests openCardRequests(Database db) {
        try {
            return new CardRequests(db);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private JComponent buildRequestPanel() {
        JPanel panel = Ui.card("Yêu cầu tạo thẻ từ khách hàng (gửi qua web / API)");
        panel.setLayout(new BorderLayout(0, 8));
        Ui.styleTable(requestTable);
        requestTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        requestTable.getColumnModel().getColumn(2).setPreferredWidth(200);
        requestTable.getColumnModel().getColumn(5).setPreferredWidth(50);
        requestTable.getColumnModel().getColumn(6).setPreferredWidth(150);
        requestTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    loadSelectedRequest();
                }
            }
        });
        JScrollPane sc = new JScrollPane(requestTable);
        sc.setPreferredSize(new Dimension(600, 150));
        sc.setMinimumSize(new Dimension(300, 150));
        panel.add(sc, BorderLayout.CENTER);

        JButton btnLoad = Ui.button("Nạp vào form phát hành", Ui.PRIMARY);
        btnLoad.addActionListener(e -> loadSelectedRequest());
        JButton btnReject = Ui.button("Từ chối yêu cầu", Ui.DANGER);
        btnReject.addActionListener(e -> rejectSelectedRequest());
        JButton btnReload = Ui.button("Làm mới", Ui.INFO);
        btnReload.addActionListener(e -> loadRequests());
        requestCount.setFont(Ui.FONT);
        requestCount.setForeground(Ui.GRAY);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(Ui.row(btnLoad, btnReject, btnReload), BorderLayout.WEST);
        south.add(requestCount, BorderLayout.EAST);
        panel.add(south, BorderLayout.SOUTH);

        loadRequests();
        // Tu lam moi danh sach moi 20 giay (backend chay o tien trinh rieng, dung chung CSDL)
        javax.swing.Timer t = new javax.swing.Timer(20_000, e -> {
            if (isDisplayable()) {
                loadRequests();
            }
        });
        t.start();
        return panel;
    }

    private void loadRequests() {
        if (!session.isAdmin()) {
            return;
        }
        if (cardRequests == null) {
            requestCount.setText("Không đọc được bảng yêu cầu.");
            return;
        }
        String selected = null;
        int row = requestTable.getSelectedRow();
        if (row >= 0 && row < pendingRequests.size()) {
            selected = pendingRequests.get(row).requestCode;
        }
        try {
            List<CardRequests.Request> list = cardRequests.listByStatus(CardRequests.PENDING);
            pendingRequests.clear();
            pendingRequests.addAll(list);
            requestModel.setRowCount(0);
            for (CardRequests.Request r : list) {
                requestModel.addRow(new Object[]{r.requestCode, r.customerCode, r.fullName, r.phone,
                    r.birthDate == null ? "" : r.birthDate, r.hasPhoto ? "Có" : "—", r.createdAt});
                if (r.requestCode.equals(selected)) {
                    int i = requestModel.getRowCount() - 1;
                    requestTable.setRowSelectionInterval(i, i);
                }
            }
            requestCount.setText(list.isEmpty() ? "Không có yêu cầu đang chờ."
                    : list.size() + " yêu cầu đang chờ phát hành");
        } catch (Exception e) {
            requestCount.setText("Không đọc được danh sách yêu cầu.");
        }
    }

    private CardRequests.Request selectedRequest() {
        int row = requestTable.getSelectedRow();
        if (row < 0 || row >= pendingRequests.size()) {
            error("Hãy chọn một yêu cầu trong danh sách.");
            return null;
        }
        return pendingRequests.get(row);
    }

    /** Nap thong tin + anh cua yeu cau vao form; admin kiem tra giay to roi bam Phat hanh. */
    private void loadSelectedRequest() {
        CardRequests.Request sel = selectedRequest();
        if (sel == null) {
            return;
        }
        try {
            CardRequests.Request r = cardRequests.get(sel.id);
            if (r == null || !CardRequests.PENDING.equals(r.status)) {
                error("Yêu cầu này không còn ở trạng thái chờ.");
                loadRequests();
                return;
            }
            isCode.setText(r.customerCode);
            isName.setText(r.fullName);
            isDob.setText(r.birthDate == null ? "" : r.birthDate);
            isPhone.setText(r.phone);
            isAddress.setText(r.address == null ? "" : r.address);
            issuePhoto = r.photo;
            if (r.photo != null) {
                showPhoto(isPhotoBox, r.photo, 120, 150);
            } else {
                isPhotoBox.setIcon(null);
                isPhotoBox.setText("Chưa có ảnh");
            }
            issueRequest = r;
            isRequestLabel.setText("Đang phát hành theo yêu cầu " + r.requestCode
                    + " – kiểm tra giấy tờ tùy thân trước khi phát hành.");
            log("Đã nạp yêu cầu " + r.requestCode + " (" + r.fullName + ") vào form phát hành.");
        } catch (Exception e) {
            error("Không đọc được yêu cầu. Vui lòng thử lại.");
        }
    }

    private void rejectSelectedRequest() {
        CardRequests.Request r = selectedRequest();
        if (r == null) {
            return;
        }
        String reason = JOptionPane.showInputDialog(this,
                "Từ chối yêu cầu " + r.requestCode + " của " + r.fullName + ".\nLý do (khách hàng sẽ thấy khi tra cứu):",
                "Từ chối yêu cầu", JOptionPane.WARNING_MESSAGE);
        if (reason == null) {
            return;
        }
        if (reason.isBlank()) {
            error("Vui lòng nhập lý do từ chối.");
            return;
        }
        try {
            if (cardRequests.reject(r.id, reason, session.username)) {
                accounts.audit(session.username, "REJECT_REQUEST", null,
                        "Từ chối yêu cầu " + r.requestCode + " – " + r.fullName + ": " + reason.trim());
                log("Đã từ chối yêu cầu " + r.requestCode + ".");
                if (issueRequest != null && issueRequest.id == r.id) {
                    clearIssueForm();
                }
            } else {
                error("Yêu cầu này không còn ở trạng thái chờ.");
            }
        } catch (Exception e) {
            error("Không cập nhật được yêu cầu. Vui lòng thử lại.");
        }
        loadRequests();
        loadAdminData();
    }

    // =====================================================================
    //  TAB 2: TAI KHOAN CHU THE
    // =====================================================================
    private JComponent buildAccountTab() {
        JPanel root = new JPanel(new GridBagLayout());
        root.setOpaque(false);

        JPanel left = Ui.card("Chủ thẻ");
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        acPhoto.setAlignmentX(Component.CENTER_ALIGNMENT);
        acName.setFont(Ui.FONT_TITLE);
        acName.setForeground(Ui.TEXT);
        acName.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel lb = new JLabel("SỐ DƯ", SwingConstants.CENTER);
        lb.setFont(Ui.FONT_BOLD);
        lb.setForeground(Ui.GRAY);
        lb.setAlignmentX(Component.CENTER_ALIGNMENT);
        acBalance.setFont(Ui.FONT_BIG);
        acBalance.setForeground(Ui.PRIMARY);
        acBalance.setAlignmentX(Component.CENTER_ALIGNMENT);
        JPanel btns = new JPanel(new GridLayout(2, 1, 0, 8));
        btns.setOpaque(false);
        btns.add(btnLogin);
        btns.add(btnLogout);
        btns.setMaximumSize(new Dimension(240, 90));
        btns.setAlignmentX(Component.CENTER_ALIGNMENT);
        left.add(acPhoto);
        left.add(Box.createVerticalStrut(10));
        left.add(acName);
        left.add(Box.createVerticalStrut(14));
        left.add(lb);
        left.add(acBalance);
        left.add(Box.createVerticalStrut(18));
        left.add(btns);

        JPanel right = Ui.card("Thông tin cá nhân");
        right.setLayout(new BorderLayout());
        JPanel form = Ui.form();
        Ui.addRow(form, 0, "Mã khách hàng", acCode);
        Ui.addRow(form, 1, "Họ và tên", acFullName);
        Ui.addRow(form, 2, "Ngày sinh", acDob);
        Ui.addRow(form, 3, "Số điện thoại", acPhone);
        Ui.addRow(form, 4, "Địa chỉ", acAddress);
        right.add(form, BorderLayout.NORTH);
        right.add(Ui.row(btnSaveInfo, btnChangePhoto, btnChangePin), BorderLayout.SOUTH);

        btnLogin.addActionListener(e -> login());
        btnLogout.addActionListener(e -> logout());
        btnSaveInfo.addActionListener(e -> saveInfo());
        btnChangePhoto.addActionListener(e -> changePhoto());
        btnChangePin.addActionListener(e -> changePin());

        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;
        g.weightx = 0.3;
        g.insets = new Insets(0, 0, 0, 16);
        root.add(left, g);
        g.gridx = 1;
        g.weightx = 0.7;
        g.insets = new Insets(0, 0, 0, 0);
        root.add(right, g);
        return root;
    }

    private void login() {
        if (!requireIssued() || !checkNotLocked()) {
            return;
        }
        String pin = PinDialog.ask(this, "Xác thực chủ thẻ", "Nhập mã PIN của thẻ:", status);
        if (pin == null) {
            return;
        }
        runCard("Đang xác thực PIN và giải mã thông tin…", () -> {
            card.verifyPin(pin);
            CardInfo info = card.getInfo();
            byte[] photo = card.downloadPhoto();
            long bal = card.getBalance()[0];
            return new LoginResult(info, photo, bal, card.getStatus());
        }, r -> {
            loggedIn = true;
            status = r.status();
            fillAccount(r.info(), r.photo(), r.balance());
            setAccountEditable(true);
            updateChips();
            loadHistory();
            log("Xác thực PIN thành công – đã giải mã thông tin chủ thẻ.");
        });
    }

    private void logout() {
        if (!card.isConnected()) {
            clearAccount();
            return;
        }
        runCard("Đang đăng xuất…", () -> {
            card.logout();
            return card.getStatus();
        }, s -> {
            status = s;
            clearAccount();
            updateChips();
        });
    }

    private void saveInfo() {
        if (!requireLogin()) {
            return;
        }
        CardInfo info = new CardInfo(acCode.getText(), acFullName.getText(), acDob.getText(), acPhone.getText(),
                acAddress.getText());
        if (info.customerCode.isEmpty() || info.fullName.isEmpty()) {
            error("Mã khách hàng và Họ tên không được để trống.");
            return;
        }
        try {
            info.toBytes();
        } catch (IllegalArgumentException ex) {
            error(ex.getMessage());
            return;
        }
        String id = status.cardId;
        runCard("Đang mã hóa và ghi thông tin xuống thẻ…", () -> {
            card.updateInfo(info);
            db.updateCustomerInfo(id, info);
            return card.getInfo();
        }, i -> {
            acName.setText(i.fullName);
            info("Đã cập nhật thông tin cá nhân trên thẻ.");
        });
    }

    private void changePhoto() {
        if (!requireLogin()) {
            return;
        }
        byte[] p = choosePhoto();
        if (p == null) {
            return;
        }
        runCard("Đang lưu ảnh xuống thẻ…", () -> {
            card.uploadPhoto(p);
            return card.downloadPhoto();
        }, photo -> {
            showPhoto(acPhoto, photo, 150, 190);
            info("Đã cập nhật ảnh chủ thẻ.");
        });
    }

    private void changePin() {
        if (!requireIssued() || !checkNotLocked()) {
            return;
        }
        String[] pins = PinDialog.askChange(this);
        if (pins == null) {
            return;
        }
        runCard("Đang đổi mã PIN…", () -> {
            card.changePin(pins[0], pins[1]);
            return card.getStatus();
        }, s -> {
            status = s;
            updateChips();
            notifyUser("Đổi mã PIN thành công", "Mã PIN của thẻ " + s.cardId + " đã được thay đổi.",
                    TrayIcon.MessageType.INFO, true);
        });
    }

    private void fillAccount(CardInfo info, byte[] photo, long balance) {
        acCode.setText(info.customerCode);
        acFullName.setText(info.fullName);
        acDob.setText(info.birthDate);
        acPhone.setText(info.phone);
        acAddress.setText(info.address);
        acName.setText(info.fullName.isEmpty() ? "(chưa có tên)" : info.fullName);
        acBalance.setText(Ui.money(balance));
        if (photo != null) {
            showPhoto(acPhoto, photo, 150, 190);
        } else {
            acPhoto.setIcon(null);
            acPhoto.setText("Chưa có ảnh");
        }
    }

    private void clearAccount() {
        loggedIn = false;
        for (JTextField f : new JTextField[]{acCode, acFullName, acDob, acPhone, acAddress}) {
            f.setText("");
        }
        acName.setText("Chưa đăng nhập");
        acBalance.setText("—");
        acPhoto.setIcon(null);
        acPhoto.setText("Chưa có ảnh");
        setAccountEditable(false);
    }

    private void setAccountEditable(boolean on) {
        for (JTextField f : new JTextField[]{acCode, acFullName, acDob, acPhone, acAddress}) {
            f.setEditable(on);
        }
        btnSaveInfo.setEnabled(on);
        btnChangePhoto.setEnabled(on);
        btnLogout.setEnabled(on);
    }

    // =====================================================================
    //  TAB 3: THANH TOAN (POS)
    // =====================================================================
    private JComponent buildPosTab() {
        JPanel root = new JPanel(new GridBagLayout());
        root.setOpaque(false);

        JPanel left = Ui.card("Sản phẩm");
        left.setLayout(new BorderLayout(0, 10));
        Ui.styleTable(productTable);
        productTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        productTable.getColumnModel().getColumn(0).setPreferredWidth(60);
        productTable.getColumnModel().getColumn(1).setPreferredWidth(240);
        productTable.getColumnModel().getColumn(2).setCellRenderer(Ui.rightRenderer());
        productTable.getColumnModel().getColumn(3).setCellRenderer(Ui.rightRenderer());
        left.add(new JScrollPane(productTable), BorderLayout.CENTER);
        spQty.setFont(Ui.FONT);
        JButton btnAdd = Ui.button("Thêm vào giỏ  →", Ui.PRIMARY);
        btnAdd.addActionListener(e -> addToCart());
        left.add(Ui.row(Ui.label("Số lượng:"), spQty, btnAdd), BorderLayout.SOUTH);

        JPanel right = Ui.card("Giỏ hàng");
        right.setLayout(new BorderLayout(0, 10));
        Ui.styleTable(cartTable);
        cartTable.getColumnModel().getColumn(0).setPreferredWidth(200);
        cartTable.getColumnModel().getColumn(1).setCellRenderer(Ui.rightRenderer());
        cartTable.getColumnModel().getColumn(2).setCellRenderer(Ui.rightRenderer());
        cartTable.getColumnModel().getColumn(3).setCellRenderer(Ui.rightRenderer());
        right.add(new JScrollPane(cartTable), BorderLayout.CENTER);

        JButton btnRemove = Ui.button("Xóa dòng", Ui.GRAY);
        btnRemove.addActionListener(e -> {
            int r = cartTable.getSelectedRow();
            if (r >= 0) {
                cart.remove(r);
                refreshCart();
            }
        });
        JButton btnClear = Ui.button("Xóa giỏ", Ui.GRAY);
        btnClear.addActionListener(e -> {
            cart.clear();
            refreshCart();
        });
        lblTotal.setFont(Ui.FONT_BIG);
        lblTotal.setForeground(Ui.DANGER);
        JButton btnPay = Ui.button("THANH TOÁN BẰNG THẺ", Ui.PRIMARY);
        btnPay.setFont(new Font("Segoe UI", Font.BOLD, 16));
        btnPay.addActionListener(e -> pay());

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(Ui.row(btnRemove, btnClear), BorderLayout.WEST);
        JPanel totalBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 4));
        totalBox.setOpaque(false);
        totalBox.add(Ui.label("Tổng cộng:"));
        totalBox.add(lblTotal);
        bottom.add(totalBox, BorderLayout.EAST);
        JPanel payRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 6));
        payRow.setOpaque(false);
        payRow.add(btnPay);
        bottom.add(payRow, BorderLayout.SOUTH);
        right.add(bottom, BorderLayout.SOUTH);

        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.BOTH;
        g.weighty = 1;
        g.weightx = 0.5;
        g.insets = new Insets(0, 0, 0, 16);
        root.add(left, g);
        g.gridx = 1;
        g.insets = new Insets(0, 0, 0, 0);
        root.add(right, g);
        return root;
    }

    private void loadProducts() {
        try {
            products.clear();
            products.addAll(db.listProducts());
            productModel.setRowCount(0);
            for (Database.Product p : products) {
                productModel.addRow(new Object[]{p.code, p.name, Ui.money(p.price), p.stock});
            }
        } catch (Exception e) {
            error("Không tải được danh sách sản phẩm: " + e.getMessage());
        }
    }

    private void addToCart() {
        int r = productTable.getSelectedRow();
        if (r < 0) {
            info("Hãy chọn một sản phẩm.");
            return;
        }
        Database.Product p = products.get(productTable.convertRowIndexToModel(r));
        int qty = (Integer) spQty.getValue();
        int inCart = 0;
        for (Database.CartItem it : cart) {
            if (it.product.id == p.id) {
                inCart += it.quantity;
            }
        }
        if (inCart + qty > p.stock) {
            error("Không đủ hàng trong kho (còn " + p.stock + ").");
            return;
        }
        for (Database.CartItem it : cart) {
            if (it.product.id == p.id) {
                it.quantity += qty;
                refreshCart();
                return;
            }
        }
        cart.add(new Database.CartItem(p, qty));
        refreshCart();
    }

    private void refreshCart() {
        cartModel.setRowCount(0);
        for (Database.CartItem it : cart) {
            cartModel.addRow(new Object[]{it.product.name, it.quantity, Ui.money(it.product.price),
                Ui.money(it.total())});
        }
        lblTotal.setText(Ui.money(cartTotal()));
    }

    private long cartTotal() {
        long t = 0;
        for (Database.CartItem it : cart) {
            t += it.total();
        }
        return t;
    }

    private void pay() {
        long total = cartTotal();
        if (total <= 0) {
            info("Giỏ hàng đang trống.");
            return;
        }
        if (!requireAuthentic() || !checkNotLocked()) {
            return;
        }
        String pin = PinDialog.ask(this, "Xác nhận thanh toán",
                "Tổng tiền thanh toán: <b>" + Ui.money(total) + "</b>\nNhập mã PIN để xác nhận:", status);
        if (pin == null) {
            return;
        }
        List<Database.CartItem> items = new ArrayList<>();
        for (Database.CartItem it : cart) {
            items.add(new Database.CartItem(it.product, it.quantity));
        }
        String cardId = status.cardId;
        PublicKey pub = cardPub;
        runCard("Đang thanh toán…", () -> {
            try {
                TxReceipt r = card.pay(pin, total, pub);
                return new PayOutcome(r, false, r.newBalance, card.getStatus());
            } catch (CardOpException e) {
                if (e.isInsufficientFunds()) {
                    // PIN dung nen phien da mo -> doc so du de bao cho khach
                    long bal = card.getBalance()[0];
                    return new PayOutcome(null, true, bal, card.getStatus());
                }
                throw e;
            }
        }, o -> {
            status = o.status();
            updateChips();
            if (o.declined()) {
                saveTx(cardId, "PAY", total, null, "DECLINED_FUNDS",
                        "Số dư không đủ (có " + Ui.money(o.balance()) + ")", items);
                notifyUser("Giao dịch bị TỪ CHỐI",
                        "Số dư trong thẻ không đủ để thanh toán.\n"
                        + "Cần thanh toán: " + Ui.money(total) + "\n"
                        + "Số dư hiện tại: " + Ui.money(o.balance()) + "\n"
                        + "Còn thiếu: " + Ui.money(total - o.balance()) + "\n"
                        + "Vui lòng nạp thêm tiền vào thẻ.", TrayIcon.MessageType.ERROR, true);
            } else {
                TxReceipt r = o.receipt();
                saveTx(cardId, "PAY", total, r, "SUCCESS", items.size() + " mặt hàng", items);
                cart.clear();
                refreshCart();
                loadProducts();
                if (loggedIn) {
                    acBalance.setText(Ui.money(r.newBalance));
                }
                notifyUser("Thanh toán thành công",
                        "Đã trừ " + Ui.money(total) + ". Số dư còn lại: " + Ui.money(r.newBalance),
                        TrayIcon.MessageType.INFO, false);
                showReceipt(r, items);
            }
            loadHistory();
        }, e -> {
            if (e instanceof CardOpException ce && (ce.isWrongPin() || ce.isLocked())) {
                saveTx(cardId, "PAY", total, null, "FAILED_PIN", ce.getMessage(), null);
            }
            handleError(e);
        });
    }

    private void showReceipt(TxReceipt r, List<Database.CartItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("<html><div style='width:360px;font-family:Segoe UI'>");
        sb.append("<h2 style='color:#0E7C66;margin:0'>BIÊN LAI THANH TOÁN</h2>");
        sb.append("<p>").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")))
                .append(" – Thẻ ").append(status.cardId).append("</p><table width='100%'>");
        for (Database.CartItem it : items) {
            sb.append("<tr><td>").append(it.product.name).append(" × ").append(it.quantity)
                    .append("</td><td align='right'>").append(Ui.money(it.total())).append("</td></tr>");
        }
        sb.append("<tr><td><b>TỔNG</b></td><td align='right'><b>").append(Ui.money(r.amount))
                .append("</b></td></tr>");
        sb.append("<tr><td>Số dư còn lại</td><td align='right'>").append(Ui.money(r.newBalance))
                .append("</td></tr></table>");
        sb.append("<p>Số giao dịch trên thẻ: #").append(r.txCounter).append("<br>");
        sb.append("Xác thực thẻ: ").append(sigText(r.signatureValid)).append("</p>");
        sb.append("</div></html>");
        JOptionPane.showMessageDialog(this, sb.toString(), "Biên lai", JOptionPane.PLAIN_MESSAGE);
    }

    // =====================================================================
    //  TAB 4: NAP TIEN
    // =====================================================================
    private JComponent buildTopUpTab() {
        JPanel root = new JPanel(new GridBagLayout());
        root.setOpaque(false);
        JPanel box = Ui.card("Nạp tiền vào thẻ");
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        tfTopUp.setFont(new Font("Segoe UI", Font.BOLD, 22));
        tfTopUp.setHorizontalAlignment(SwingConstants.RIGHT);
        ((AbstractDocument) tfTopUp.getDocument()).setDocumentFilter(new Ui.DigitsFilter(10));
        tfTopUp.setMaximumSize(new Dimension(420, 50));
        tfTopUp.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel quick = new JPanel(new GridLayout(1, 4, 8, 0));
        quick.setOpaque(false);
        quick.setAlignmentX(Component.LEFT_ALIGNMENT);
        quick.setMaximumSize(new Dimension(420, 40));
        for (long v : new long[]{50_000, 100_000, 200_000, 500_000}) {
            JButton b = Ui.button(v / 1000 + "K", Ui.INFO);
            b.addActionListener(e -> tfTopUp.setText(String.valueOf(v)));
            quick.add(b);
        }
        JButton btn = Ui.button("NẠP TIỀN", Ui.PRIMARY);
        btn.setAlignmentX(Component.LEFT_ALIGNMENT);
        btn.addActionListener(e -> topUp());
        JLabel hint = new JLabel("<html><div style='width:400px;color:#64748B'>Mỗi lần nạp tiền đều yêu cầu "
                + "chủ thẻ nhập mã PIN.</div></html>");
        hint.setFont(Ui.FONT);
        hint.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel l = Ui.label("Số tiền (VNĐ):");
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(l);
        box.add(Box.createVerticalStrut(6));
        box.add(tfTopUp);
        box.add(Box.createVerticalStrut(10));
        box.add(quick);
        box.add(Box.createVerticalStrut(16));
        box.add(btn);
        box.add(Box.createVerticalStrut(16));
        box.add(hint);
        box.setPreferredSize(new Dimension(480, 400));
        root.add(box);
        return root;
    }

    private void topUp() {
        long amount;
        try {
            amount = Long.parseLong(tfTopUp.getText().trim());
        } catch (NumberFormatException e) {
            amount = 0;
        }
        if (amount <= 0 || amount > SmartCardWork.MAX_AMOUNT) {
            error("Số tiền nạp không hợp lệ.");
            return;
        }
        if (!requireAuthentic() || !checkNotLocked()) {
            return;
        }
        long amt = amount;
        String pin = PinDialog.ask(this, "Xác nhận nạp tiền",
                "Nạp <b>" + Ui.money(amt) + "</b> vào thẻ.\nNhập mã PIN để xác nhận:", status);
        if (pin == null) {
            return;
        }
        String cardId = status.cardId;
        PublicKey pub = cardPub;
        runCard("Đang nạp tiền…", () -> {
            TxReceipt r = card.topUp(pin, amt, pub);
            return new PayOutcome(r, false, r.newBalance, card.getStatus());
        }, o -> {
            status = o.status();
            updateChips();
            TxReceipt r = o.receipt();
            saveTx(cardId, "TOPUP", amt, r, "SUCCESS", "Nạp tiền tại quầy", null);
            tfTopUp.setText("");
            if (loggedIn) {
                acBalance.setText(Ui.money(r.newBalance));
            }
            notifyUser("Nạp tiền thành công", "Đã nạp " + Ui.money(amt) + ". Số dư mới: "
                    + Ui.money(r.newBalance) + "\nXác thực thẻ: " + sigTextPlain(r.signatureValid),
                    TrayIcon.MessageType.INFO, true);
            loadHistory();
        }, e -> {
            if (e instanceof CardOpException ce && (ce.isWrongPin() || ce.isLocked())) {
                saveTx(cardId, "TOPUP", amt, null, "FAILED_PIN", ce.getMessage(), null);
            }
            handleError(e);
        });
    }

    // =====================================================================
    //  TAB 5: LICH SU & THONG BAO
    // =====================================================================
    private JComponent buildHistoryTab() {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setOpaque(false);

        JPanel top = Ui.card("Lịch sử giao dịch của thẻ");
        top.setLayout(new BorderLayout(0, 8));
        JTable txTable = new JTable(txModel);
        Ui.styleTable(txTable);
        txTable.getColumnModel().getColumn(0).setPreferredWidth(40);
        txTable.getColumnModel().getColumn(1).setPreferredWidth(150);
        txTable.getColumnModel().getColumn(3).setCellRenderer(Ui.rightRenderer());
        txTable.getColumnModel().getColumn(4).setCellRenderer(Ui.rightRenderer());
        txTable.getColumnModel().getColumn(7).setPreferredWidth(220);
        top.add(new JScrollPane(txTable), BorderLayout.CENTER);
        JButton btnReload = Ui.button("Làm mới", Ui.INFO);
        btnReload.addActionListener(e -> loadHistory());
        top.add(Ui.row(btnReload), BorderLayout.SOUTH);

        JPanel bottom = Ui.card("Thông báo gửi tới chủ thẻ");
        bottom.setLayout(new BorderLayout());
        JTable notiTable = new JTable(notiModel);
        Ui.styleTable(notiTable);
        notiTable.getColumnModel().getColumn(0).setPreferredWidth(150);
        notiTable.getColumnModel().getColumn(1).setPreferredWidth(180);
        notiTable.getColumnModel().getColumn(2).setPreferredWidth(600);
        bottom.add(new JScrollPane(notiTable), BorderLayout.CENTER);

        JSplitPane sp = new JSplitPane(JSplitPane.VERTICAL_SPLIT, top, bottom);
        sp.setResizeWeight(0.6);
        sp.setBorder(null);
        sp.setOpaque(false);
        root.add(sp, BorderLayout.CENTER);
        return root;
    }

    private void loadHistory() {
        txModel.setRowCount(0);
        notiModel.setRowCount(0);
        if (status == null || !status.issued) {
            return;
        }
        try {
            for (Database.TxRow r : db.listTransactions(status.cardId)) {
                txModel.addRow(new Object[]{r.id, r.createdAt, "PAY".equals(r.type) ? "Thanh toán" : "Nạp tiền",
                    Ui.money(r.amount), r.balanceAfter == null ? "" : Ui.money(r.balanceAfter),
                    statusText(r.status), r.status.equals("SUCCESS") ? sigTextPlain(r.signatureValid) : "",
                    r.note == null ? "" : r.note});
            }
            for (Database.NotificationRow n : db.listNotifications(status.cardId)) {
                notiModel.addRow(new Object[]{n.createdAt, n.title, n.message.replace("\n", "  ")});
            }
        } catch (Exception e) {
            log("Lỗi đọc lịch sử: " + e.getMessage());
        }
    }

    private static String statusText(String s) {
        switch (s) {
            case "SUCCESS": return "Thành công";
            case "DECLINED_FUNDS": return "Từ chối – không đủ tiền";
            case "FAILED_PIN": return "Thất bại – PIN";
            default: return s;
        }
    }

    // =====================================================================
    //  TAB QUAN TRI (chi admin): mo khoa the, tai khoan, nhat ky
    // =====================================================================
    private JComponent buildAdminTab() {
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setOpaque(false);

        JPanel unlock = Ui.card("Mở khóa thẻ / Đặt lại PIN");
        unlock.setLayout(new BorderLayout(0, 10));
        adminCardInfo.setFont(Ui.FONT);
        adminCardInfo.setVerticalAlignment(SwingConstants.TOP);
        unlock.add(adminCardInfo, BorderLayout.CENTER);
        btnUnlock.addActionListener(e -> unlockCard());
        btnResetPin.addActionListener(e -> resetPin());
        unlock.add(Ui.row(btnUnlock, btnResetPin), BorderLayout.SOUTH);

        JPanel acc = Ui.card("Tài khoản phần mềm");
        acc.setLayout(new BorderLayout(0, 8));
        JTable accTable = new JTable(accountModel);
        Ui.styleTable(accTable);
        accTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane accScroll = new JScrollPane(accTable);
        accScroll.setPreferredSize(new Dimension(420, 150));
        acc.add(accScroll, BorderLayout.CENTER);
        JButton btnAdd = Ui.button("Thêm tài khoản", Ui.PRIMARY);
        btnAdd.addActionListener(e -> addAccount());
        JButton btnDel = Ui.button("Xóa tài khoản", Ui.DANGER);
        btnDel.addActionListener(e -> {
            int row = accTable.getSelectedRow();
            if (row < 0) {
                error("Hãy chọn tài khoản cần xóa.");
                return;
            }
            deleteAccount((String) accountModel.getValueAt(row, 0));
        });
        acc.add(Ui.row(btnAdd, btnDel), BorderLayout.SOUTH);

        JPanel topRow = new JPanel(new GridLayout(1, 2, 16, 0));
        topRow.setOpaque(false);
        topRow.add(unlock);
        topRow.add(acc);
        root.add(topRow, BorderLayout.NORTH);

        JPanel audit = Ui.card("Nhật ký quản trị (đăng nhập, phát hành, mở khóa thẻ…)");
        audit.setLayout(new BorderLayout(0, 8));
        JTable auditTable = new JTable(auditModel);
        Ui.styleTable(auditTable);
        auditTable.getColumnModel().getColumn(0).setPreferredWidth(150);
        auditTable.getColumnModel().getColumn(4).setPreferredWidth(380);
        audit.add(new JScrollPane(auditTable), BorderLayout.CENTER);
        JButton btnReload = Ui.button("Làm mới", Ui.INFO);
        btnReload.addActionListener(e -> loadAdminData());
        audit.add(Ui.row(btnReload), BorderLayout.SOUTH);
        root.add(audit, BorderLayout.CENTER);

        loadAdminData();
        updateAdminPanel();
        return root;
    }

    private void loadAdminData() {
        if (!session.isAdmin()) {
            return;
        }
        accountModel.setRowCount(0);
        auditModel.setRowCount(0);
        try {
            for (Accounts.Account a : accounts.listAccounts()) {
                accountModel.addRow(new Object[]{a.username, a.fullName, a.role.label, a.createdAt});
            }
            for (Accounts.AuditRow r : accounts.auditLog(200)) {
                auditModel.addRow(new Object[]{r.createdAt, r.username, actionText(r.action),
                    r.cardId == null ? "" : r.cardId, r.detail == null ? "" : r.detail});
            }
        } catch (Exception e) {
            log("Không đọc được dữ liệu quản trị.");
        }
    }

    private static String actionText(String a) {
        switch (a) {
            case "LOGIN": return "Đăng nhập";
            case "LOGOUT": return "Đăng xuất";
            case "ISSUE_CARD": return "Phát hành thẻ";
            case "APPROVE_REQUEST": return "Hoàn tất yêu cầu online";
            case "REJECT_REQUEST": return "Từ chối yêu cầu online";
            case "UNLOCK_CARD": return "Mở khóa thẻ";
            case "RESET_PIN": return "Đặt lại PIN";
            case "CREATE_ACCOUNT": return "Tạo tài khoản";
            case "DELETE_ACCOUNT": return "Xóa tài khoản";
            case "CHANGE_PASSWORD": return "Đổi mật khẩu";
            default: return a;
        }
    }

    /** Cap nhat khung "Mo khoa the" theo trang thai the dang cam. */
    private void updateAdminPanel() {
        if (!session.isAdmin()) {
            return;
        }
        String html;
        boolean canUnlock = false;
        boolean canReset = false;
        if (!card.isConnected() || status == null) {
            html = "Chưa kết nối thẻ. Chọn đầu đọc và bấm <b>Kết nối</b>.";
        } else if (!status.issued) {
            html = "Thẻ trắng (chưa phát hành).";
        } else if (!status.adminKey) {
            html = "Thẻ <b>" + status.cardId + "</b> được phát hành trước khi có chức năng phân quyền nên "
                    + "<b>không có khóa quản trị viên</b>.<br>Không thể mở khóa – hãy phát hành thẻ mới.";
        } else if (status.locked) {
            html = "Thẻ <b>" + status.cardId + "</b>: <span style='color:#DC2626'><b>ĐANG BỊ KHÓA</b></span>"
                    + " (nhập sai PIN " + status.maxTries + " lần).<br><br>"
                    + "Kiểm tra giấy tờ tùy thân của chủ thẻ trước khi thao tác.<br>"
                    + "• <b>Mở khóa thẻ</b>: chủ thẻ còn nhớ PIN – giữ nguyên PIN, đặt lại "
                    + status.maxTries + " lần nhập.<br>"
                    + "• <b>Đặt lại PIN</b>: chủ thẻ quên PIN – cấp PIN mới, mở khóa luôn.";
            canUnlock = true;
            canReset = true;
        } else {
            html = "Thẻ <b>" + status.cardId + "</b>: <span style='color:#16A34A'><b>không bị khóa</b></span>"
                    + " – còn " + status.triesLeft + "/" + status.maxTries + " lần nhập PIN.<br><br>"
                    + "Chủ thẻ quên PIN: kiểm tra giấy tờ tùy thân rồi bấm <b>Đặt lại PIN</b>.";
            canReset = true;
        }
        if (canReset && !status.escrow) {
            html += "<br><br><span style='color:#DC2626'>Thẻ này phát hành trước khi có chức năng đặt lại PIN "
                    + "nên không đặt lại PIN được.</span>";
            canReset = false;
        }
        if (canReset && cardPub == null) {
            html += "<br><br><span style='color:#DC2626'>Thẻ chưa đăng ký trong CSDL nên không đặt lại PIN được."
                    + "</span>";
            canReset = false;
        }
        adminCardInfo.setText("<html><div style='width:380px'>" + html + "</div></html>");
        btnUnlock.setEnabled(canUnlock);
        btnResetPin.setEnabled(canReset);
    }

    /** Chu the quen PIN: admin cap PIN moi (sinh ngau nhien) ma khong mat du lieu tren the. */
    private void resetPin() {
        if (!session.isAdmin()) {
            error("Chỉ quản trị viên (admin) mới được đặt lại mã PIN.");
            return;
        }
        if (!requireAuthentic() || !status.escrow) {
            updateAdminPanel();
            return;
        }
        String id = status.cardId;
        if (JOptionPane.showConfirmDialog(this, "Đã xác minh danh tính chủ thẻ (CMND/CCCD)?\n"
                        + "Đặt lại mã PIN cho thẻ " + id + "? Mã PIN cũ sẽ không dùng được nữa.",
                "Đặt lại mã PIN", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        String pin = PinGenerator.generate();
        PublicKey pub = cardPub;
        runCard("Đang đặt lại mã PIN…", () -> {
            accounts.resetPin(session, card, id, pub, pin);
            return card.getStatus();
        }, s -> {
            status = s;
            loggedIn = false;
            clearAccount();
            updateChips();
            loadAdminData();
            String holder = null;
            try {
                Database.Customer c = db.findCustomer(id);
                holder = c == null ? null : c.fullName;
            } catch (Exception ignored) {
                // chi de hien ten
            }
            log("Đã đặt lại mã PIN cho thẻ " + id + " (PIN mới sinh tự động).");
            PinDialog.showReset(this, id, holder, pin);
            notifyUser("Mã PIN đã được đặt lại", "Quản trị viên " + session.username + " đã cấp mã PIN mới cho thẻ "
                    + id + ".\nThẻ đã được mở khóa. Chủ thẻ nên đổi mã PIN ở tab Tài khoản chủ thẻ.",
                    TrayIcon.MessageType.INFO, false);
        });
    }

    private void unlockCard() {
        if (!session.isAdmin()) {
            error("Chỉ quản trị viên (admin) mới được mở khóa thẻ.");
            return;
        }
        if (!requireIssued() || !status.locked || !status.adminKey) {
            updateAdminPanel();
            return;
        }
        String id = status.cardId;
        if (JOptionPane.showConfirmDialog(this, "Đã xác minh danh tính chủ thẻ?\nMở khóa thẻ " + id + "?",
                "Mở khóa thẻ", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        runCard("Đang mở khóa thẻ…", () -> {
            accounts.unlockCard(session, card, id);
            return card.getStatus();
        }, s -> {
            status = s;
            updateChips();
            loadAdminData();
            notifyUser("Thẻ đã được mở khóa", "Quản trị viên " + session.username + " đã mở khóa thẻ " + id
                    + ".\nChủ thẻ có " + s.maxTries + " lần nhập mã PIN.", TrayIcon.MessageType.INFO, true);
        });
    }

    private void addAccount() {
        JTextField tfUser = Ui.field(18);
        JTextField tfName = Ui.field(18);
        javax.swing.JPasswordField pf = Ui.passwordField();
        JComboBox<Accounts.Role> cbRole = new JComboBox<>(new Accounts.Role[]{Accounts.Role.USER, Accounts.Role.ADMIN});
        cbRole.setFont(Ui.FONT);
        cbRole.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(javax.swing.JList<?> l, Object v, int i, boolean s,
                                                          boolean f) {
                return super.getListCellRendererComponent(l, ((Accounts.Role) v).label, i, s, f);
            }
        });
        JPanel form = Ui.form();
        Ui.addRow(form, 0, "Tên đăng nhập", tfUser);
        Ui.addRow(form, 1, "Họ tên", tfName);
        Ui.addRow(form, 2, "Mật khẩu ban đầu", pf);
        Ui.addRow(form, 3, "Vai trò", cbRole);
        while (JOptionPane.showConfirmDialog(this, form, "Thêm tài khoản", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                accounts.createAccount(session, tfUser.getText(), tfName.getText(), new String(pf.getPassword()),
                        (Accounts.Role) cbRole.getSelectedItem());
                log("Đã tạo tài khoản " + tfUser.getText().trim() + " (người dùng phải đổi mật khẩu khi đăng nhập lần đầu).");
                loadAdminData();
                return;
            } catch (IllegalArgumentException | SecurityException ex) {
                error(ex.getMessage());
            } catch (Exception ex) {
                ex.printStackTrace();
                error("Không tạo được tài khoản. Vui lòng thử lại.");
                return;
            }
        }
    }

    private void deleteAccount(String username) {
        if (JOptionPane.showConfirmDialog(this, "Xóa tài khoản " + username + "?", "Xóa tài khoản",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            accounts.deleteAccount(session, username);
            loadAdminData();
        } catch (IllegalArgumentException | SecurityException ex) {
            error(ex.getMessage());
        } catch (Exception ex) {
            ex.printStackTrace();
            error("Không xóa được tài khoản. Vui lòng thử lại.");
        }
    }

    // =====================================================================
    //  NHAT KY APDU
    // =====================================================================
    private JComponent buildLogPanel() {
        JPanel p = Ui.card("Nhật ký hoạt động");
        p.setLayout(new BorderLayout());
        logArea.setEditable(false);
        logArea.setFont(Ui.FONT_MONO);
        logArea.setBackground(new Color(0x0F172A));
        logArea.setForeground(new Color(0xA7F3D0));
        logArea.setCaretColor(Color.WHITE);
        logArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane sp = new JScrollPane(logArea);
        sp.setPreferredSize(new Dimension(100, 150));
        p.add(sp, BorderLayout.CENTER);
        JButton clear = Ui.button("Xóa", Ui.GRAY);
        clear.addActionListener(e -> logArea.setText(""));
        JPanel east = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        east.setOpaque(false);
        east.add(clear);
        p.add(east, BorderLayout.EAST);
        JPanel outer = new JPanel(new BorderLayout());
        outer.setBackground(Ui.BG);
        outer.setBorder(BorderFactory.createEmptyBorder(0, 16, 12, 16));
        outer.add(p);
        return outer;
    }

    private void log(String s) {
        String line = "[" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + s + "\n";
        if (javax.swing.SwingUtilities.isEventDispatchThread()) {
            logArea.append(line);
            logArea.setCaretPosition(logArea.getDocument().getLength());
        } else {
            javax.swing.SwingUtilities.invokeLater(() -> log(s));
        }
    }

    // =====================================================================
    //  KET NOI THE
    // =====================================================================
    private void refreshReaders() {
        cbReader.removeAllItems();
        for (String r : PcscTransport.listReaders()) {
            cbReader.addItem(r);
        }
        if (cbReader.getItemCount() == 0) {
            log("Không tìm thấy đầu đọc thẻ. Hãy kiểm tra kết nối đầu đọc rồi bấm \"Làm mới\".");
            return;
        }
        // Chon san dau doc phu hop (JCIDE: "Contact Reader 0"; Oracle simulator: "Oracle Java Card PCSC Reader 0")
        String preferred = PcscTransport.preferredReader();
        if (preferred != null) {
            cbReader.setSelectedItem(preferred);
            log("Đầu đọc được chọn: " + preferred);
        }
    }

    private void toggleConnect() {
        if (card.isConnected()) {
            card.disconnect();
            status = null;
            cardPub = null;
            authentic = false;
            clearAccount();
            updateChips();
            loadHistory();
            return;
        }
        String reader = (String) cbReader.getSelectedItem();
        runCard("Đang kết nối thẻ…", () -> {
            card.connectCard(PcscTransport.open(reader));
            CardStatus st = card.getStatus();
            PublicKey pub = null;
            boolean ok = false;
            if (st.issued) {
                pub = db.findPublicKey(st.cardId);
                if (pub != null) {
                    ok = card.authenticate(st.cardId, pub);
                }
            }
            return new ConnectResult(st, pub, ok);
        }, r -> {
            status = r.status();
            cardPub = r.pub();
            authentic = r.authentic();
            loggedIn = false;
            updateChips();
            loadHistory();
            if (!status.issued) {
                log("Thẻ trắng – vào tab \"Phát hành thẻ\" để khởi tạo.");
            } else if (cardPub == null) {
                error("Thẻ " + status.cardId + " chưa được đăng ký trong hệ thống của siêu thị.\n"
                        + "Không thể xác thực thẻ nên không cho phép giao dịch.");
            } else if (!authentic) {
                error("CẢNH BÁO: Thẻ KHÔNG vượt qua xác thực (có thể là thẻ giả).");
            } else {
                log("Xác thực thẻ thành công – thẻ hợp lệ.");
            }
        });
    }

    // =====================================================================
    //  TIEN ICH GIAO DIEN
    // =====================================================================
    private <T> void runCard(String busy, Callable<T> job, Consumer<T> ok) {
        runCard(busy, job, ok, this::handleError);
    }

    private <T> void runCard(String busy, Callable<T> job, Consumer<T> ok, Consumer<Exception> err) {
        lblBusy.setText(busy);
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return job.call();
            }

            @Override
            protected void done() {
                lblBusy.setText(" ");
                setCursor(Cursor.getDefaultCursor());
                try {
                    T v = get();
                    if (ok != null) {
                        ok.accept(v);
                    }
                } catch (ExecutionException ee) {
                    Throwable c = ee.getCause();
                    err.accept(c instanceof Exception ? (Exception) c : new Exception(c));
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void handleError(Exception e) {
        if (e instanceof CardOpException ce) {
            log("Lỗi: " + ce.getMessage());
            if (ce.isWrongPin()) {
                notifyUser("Cảnh báo: nhập sai mã PIN", ce.getMessage()
                        + "\nNếu nhập sai " + (status == null ? 3 : status.maxTries)
                        + " lần liên tiếp, thẻ sẽ bị khóa và chỉ quản trị viên mới mở được.",
                        TrayIcon.MessageType.WARNING, true);
            } else if (ce.isLocked()) {
                notifyUser("Thẻ bị KHÓA", "Nhập sai mã PIN quá số lần cho phép.\n"
                        + "Thẻ chỉ được mở lại bởi quản trị viên (admin) tại quầy dịch vụ khách hàng"
                        + " (nếu quên PIN, quản trị viên sẽ cấp mã PIN mới)."
                        + (session.isAdmin() ? "\nQuản trị viên: vào tab \"Quản trị\" để mở khóa." : ""),
                        TrayIcon.MessageType.ERROR, true);
            } else {
                error(ce.getMessage());
            }
            if (ce.isWrongPin() || ce.isLocked()) {
                loggedIn = false;
                clearAccount();
            }
            refreshStatus();
        } else {
            e.printStackTrace();
            log("Đã xảy ra lỗi. Vui lòng kiểm tra kết nối thẻ và thử lại.");
            error("Đã xảy ra lỗi. Vui lòng kiểm tra kết nối thẻ và thử lại.");
        }
    }

    private void refreshStatus() {
        if (!card.isConnected()) {
            return;
        }
        runCard("Đang đọc trạng thái thẻ…", card::getStatus, s -> {
            status = s;
            updateChips();
        }, e -> log("Không đọc được trạng thái thẻ."));
    }

    private void updateChips() {
        boolean conn = card.isConnected();
        Ui.setChip(chipConn, conn ? "● Đã kết nối" : "○ Chưa kết nối", conn ? Ui.OK : Ui.GRAY);
        btnConnect.setText(conn ? "Ngắt kết nối" : "Kết nối");
        if (!conn || status == null) {
            Ui.setChip(chipCard, "Thẻ: —", Ui.GRAY);
            Ui.setChip(chipRsa, "Xác thực: —", Ui.GRAY);
            Ui.setChip(chipPin, "PIN: —", Ui.GRAY);
        } else if (!status.issued) {
            Ui.setChip(chipCard, "Thẻ trắng (chưa phát hành)", Ui.ACCENT);
            Ui.setChip(chipRsa, "Xác thực: —", Ui.GRAY);
            Ui.setChip(chipPin, "PIN: chưa đặt", Ui.GRAY);
        } else {
            Ui.setChip(chipCard, "Thẻ: " + status.cardId, Ui.INFO);
            if (authentic) {
                Ui.setChip(chipRsa, "Thẻ hợp lệ", Ui.OK);
            } else if (cardPub == null) {
                Ui.setChip(chipRsa, "Thẻ chưa đăng ký", Ui.ACCENT);
            } else {
                Ui.setChip(chipRsa, "Thẻ KHÔNG hợp lệ", Ui.DANGER);
            }
            if (loggedIn) {
                Ui.setChip(chipPin, "Đã xác thực PIN", Ui.OK);
            } else {
                Ui.setChip(chipPin, "PIN: còn " + status.triesLeft + "/" + status.maxTries + " lần",
                        status.triesLeft <= 1 ? Ui.DANGER : Ui.INFO);
            }
        }
        updateLockChip();
        updateAdminPanel();
    }

    private void updateLockChip() {
        if (status == null || !status.locked || !card.isConnected()) {
            chipLock.setVisible(false);
            return;
        }
        Ui.setChip(chipLock, "THẺ BỊ KHÓA – cần quản trị viên mở khóa", Ui.DANGER);
        chipLock.setVisible(true);
    }

    private boolean requireConnected() {
        if (!card.isConnected()) {
            error("Chưa kết nối thẻ. Hãy chọn đầu đọc và bấm \"Kết nối\".");
            return false;
        }
        return true;
    }

    private boolean requireIssued() {
        if (!requireConnected()) {
            return false;
        }
        if (status == null || !status.issued) {
            error("Thẻ chưa được phát hành. Hãy vào tab \"Phát hành thẻ\".");
            return false;
        }
        return true;
    }

    private boolean requireAuthentic() {
        if (!requireIssued()) {
            return false;
        }
        if (!authentic) {
            error("Thẻ chưa vượt qua xác thực – không cho phép giao dịch.");
            return false;
        }
        return true;
    }

    private boolean requireLogin() {
        if (!requireIssued()) {
            return false;
        }
        if (!loggedIn) {
            error("Hãy đăng nhập bằng mã PIN trước.");
            return false;
        }
        return true;
    }

    /** Kiem tra nhanh phia may tram (the van la noi quyet dinh cuoi cung). */
    private boolean checkNotLocked() {
        if (status != null && status.locked) {
            error("Thẻ đang bị khóa do nhập sai PIN 3 lần.\n"
                    + (session.isAdmin() ? "Vào tab \"Quản trị\" để mở khóa thẻ."
                    : "Chỉ quản trị viên (admin) mới mở khóa được thẻ."));
            return false;
        }
        return true;
    }

    private void saveTx(String cardId, String type, long amount, TxReceipt r, String st, String note,
                        List<Database.CartItem> items) {
        try {
            db.saveTransaction(cardId, type, amount, r, st, note, items);
        } catch (Exception e) {
            log("Không lưu được dữ liệu. Vui lòng thử lại.");
        }
    }

    /** Gui thong bao toi chu the: luu CSDL + thong bao he thong (khay) + hop thoai. */
    private void notifyUser(String title, String message, TrayIcon.MessageType type, boolean dialog) {
        String cardId = status == null ? null : status.cardId;
        try {
            db.addNotification(cardId, title, message);
        } catch (Exception e) {
            log("Lỗi ghi thông báo: " + e.getMessage());
        }
        if (trayIcon != null) {
            trayIcon.displayMessage(title, message, type);
        }
        log("[THÔNG BÁO] " + title + " – " + message.replace("\n", " "));
        loadHistory();
        if (dialog) {
            int jt = type == TrayIcon.MessageType.ERROR ? JOptionPane.ERROR_MESSAGE
                    : type == TrayIcon.MessageType.WARNING ? JOptionPane.WARNING_MESSAGE
                    : JOptionPane.INFORMATION_MESSAGE;
            JOptionPane.showMessageDialog(this, message, title, jt);
        }
    }

    private void setupTray() {
        if (!SystemTray.isSupported()) {
            return;
        }
        try {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(Ui.PRIMARY);
            g.fillRoundRect(0, 2, 16, 12, 4, 4);
            g.setColor(Ui.ACCENT);
            g.fillRect(2, 6, 5, 4);
            g.dispose();
            trayIcon = new TrayIcon(img, "MarketCard");
            trayIcon.setImageAutoSize(true);
            SystemTray.getSystemTray().add(trayIcon);
        } catch (Exception e) {
            trayIcon = null;
        }
    }

    private byte[] choosePhoto() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Ảnh (jpg, png, bmp, gif)", "jpg", "jpeg", "png", "bmp", "gif"));
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File f = fc.getSelectedFile();
        try {
            byte[] data = Ui.compressPhoto(f, SmartCardWork.PHOTO_MAX);
            return data;
        } catch (Exception e) {
            error(e.getMessage());
            return null;
        }
    }

    private static void showPhoto(JLabel box, byte[] data, int w, int h) {
        ImageIcon icon = Ui.photoIcon(data, w, h);
        box.setIcon(icon);
        box.setText(icon == null ? "Ảnh lỗi" : "");
    }

    private static String sigText(Boolean v) {
        if (v == null) {
            return "<span style='color:#64748B'>không kiểm tra</span>";
        }
        return v ? "<b style='color:#16A34A'>hợp lệ</b>" : "<b style='color:#DC2626'>KHÔNG hợp lệ</b>";
    }

    private static String sigTextPlain(Boolean v) {
        return v == null ? "—" : v ? "hợp lệ" : "không hợp lệ";
    }

    private void error(String msg) {
        JOptionPane.showMessageDialog(this, msg, "MarketCard", JOptionPane.ERROR_MESSAGE);
    }

    private void info(String msg) {
        JOptionPane.showMessageDialog(this, msg, "MarketCard", JOptionPane.INFORMATION_MESSAGE);
    }

    private static JComponent wrap(JComponent c) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBackground(Ui.BG);
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        p.add(c);
        return p;
    }

    private static DefaultTableModel readOnlyModel(String... cols) {
        return new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
    }
}
