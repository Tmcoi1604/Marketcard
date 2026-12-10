package marketcard.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * Man hinh dang nhap phan mem. Vai tro (admin / user) duoc xac dinh TU DONG theo tai khoan.
 * Sai mat khau 5 lan lien tiep -> tam khoa dang nhap 30 giay.
 */
public final class LoginDialog {

    private static final int MAX_FAILS = 5;
    private static final long WAIT_MS = 30_000;

    private LoginDialog() {
    }

    /** Tra ve phien dang nhap, hoac null neu nguoi dung dong cua so. */
    public static Accounts.Session show(Accounts accounts) {
        JDialog d = new JDialog((java.awt.Frame) null, "MarketCard – Đăng nhập", true);
        d.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel header = Ui.gradient(Ui.PRIMARY_DARK, Ui.PRIMARY);
        header.setLayout(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 22));
        JLabel t1 = new JLabel("MARKETCARD");
        t1.setFont(new Font("Segoe UI", Font.BOLD, 24));
        t1.setForeground(Color.WHITE);
        JLabel t2 = new JLabel("Đăng nhập phần mềm máy trạm");
        t2.setFont(Ui.FONT);
        t2.setForeground(new Color(0xD1FAE5));
        header.add(t1, BorderLayout.NORTH);
        header.add(t2, BorderLayout.SOUTH);

        JTextField tfUser = Ui.field(18);
        JPasswordField pf = Ui.passwordField();
        JPanel form = Ui.form();
        Ui.addRow(form, 0, "Tên đăng nhập", tfUser);
        Ui.addRow(form, 1, "Mật khẩu", pf);
        JLabel note = new JLabel("<html><div style='width:300px;color:#64748B'>"
                + "Quyền <b>Quản trị viên</b> hoặc <b>Nhân viên</b> được xác định tự động theo tài khoản."
                + "</div></html>");
        note.setFont(Ui.FONT);
        JLabel msg = new JLabel(" ");
        msg.setFont(Ui.FONT);
        msg.setForeground(Ui.DANGER);

        JButton btnLogin = Ui.button("Đăng nhập", Ui.PRIMARY);
        JButton btnExit = Ui.button("Thoát", Ui.GRAY);

        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setBackground(Color.WHITE);
        body.setBorder(BorderFactory.createEmptyBorder(16, 22, 12, 22));
        body.add(form, BorderLayout.NORTH);
        body.add(note, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(msg, BorderLayout.NORTH);
        south.add(Ui.row(btnLogin, btnExit), BorderLayout.SOUTH);
        body.add(south, BorderLayout.SOUTH);

        JPanel root = new JPanel(new BorderLayout());
        root.add(header, BorderLayout.NORTH);
        root.add(body, BorderLayout.CENTER);
        d.setContentPane(root);
        d.getRootPane().setDefaultButton(btnLogin);

        Accounts.Session[] result = new Accounts.Session[1];
        int[] fails = {0};
        long[] waitUntil = {0};

        btnExit.addActionListener(e -> d.dispose());
        btnLogin.addActionListener(e -> {
            long now = System.currentTimeMillis();
            if (now < waitUntil[0]) {
                msg.setText("Sai quá nhiều lần. Thử lại sau " + ((waitUntil[0] - now) / 1000 + 1) + " giây.");
                return;
            }
            String user = tfUser.getText().trim();
            String pw = new String(pf.getPassword());
            if (user.isEmpty() || pw.isEmpty()) {
                msg.setText("Vui lòng nhập tên đăng nhập và mật khẩu.");
                return;
            }
            try {
                Accounts.Session s = accounts.login(user, pw);
                if (s.mustChangePassword && !forceChange(d, accounts, s, pw)) {
                    msg.setText("Bạn cần đổi mật khẩu mặc định để tiếp tục.");
                    pf.setText("");
                    return;
                }
                result[0] = s;
                d.dispose();
            } catch (SecurityException ex) {
                fails[0]++;
                pf.setText("");
                if (fails[0] >= MAX_FAILS) {
                    fails[0] = 0;
                    waitUntil[0] = System.currentTimeMillis() + WAIT_MS;
                    msg.setText("Sai " + MAX_FAILS + " lần. Tạm khóa đăng nhập 30 giây.");
                } else {
                    msg.setText(ex.getMessage() + " (lần " + fails[0] + "/" + MAX_FAILS + ")");
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                msg.setText("Không đăng nhập được. Vui lòng thử lại.");
            }
        });

        d.pack();
        d.setResizable(false);
        d.setLocationRelativeTo(null);
        SwingUtilities.invokeLater(tfUser::requestFocusInWindow);
        d.setVisible(true);
        return result[0];
    }

    /** Doi mat khau lan dau (tai khoan mac dinh). Tra ve true neu doi thanh cong. */
    private static boolean forceChange(Component parent, Accounts accounts, Accounts.Session s, String current) {
        JOptionPane.showMessageDialog(parent, "Đây là lần đăng nhập đầu tiên (mật khẩu mặc định).\n"
                + "Vui lòng đặt mật khẩu mới.", "Đổi mật khẩu", JOptionPane.INFORMATION_MESSAGE);
        return askChange(parent, accounts, s, current);
    }

    /** Hop thoai doi mat khau. current != null: bo qua o "mat khau hien tai". */
    public static boolean askChange(Component parent, Accounts accounts, Accounts.Session s, String current) {
        while (true) {
            JPasswordField oldPf = Ui.passwordField();
            JPasswordField newPf = Ui.passwordField();
            JPasswordField cfPf = Ui.passwordField();
            JPanel form = Ui.form();
            int row = 0;
            if (current == null) {
                Ui.addRow(form, row++, "Mật khẩu hiện tại", oldPf);
            }
            Ui.addRow(form, row++, "Mật khẩu mới (≥ " + Accounts.MIN_PASSWORD + " ký tự)", newPf);
            Ui.addRow(form, row, "Nhập lại mật khẩu mới", cfPf);
            int r = JOptionPane.showConfirmDialog(parent, form, "Đổi mật khẩu – " + s.username,
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                return false;
            }
            String oldPw = current != null ? current : new String(oldPf.getPassword());
            String newPw = new String(newPf.getPassword());
            String err = null;
            if (!newPw.equals(new String(cfPf.getPassword()))) {
                err = "Mật khẩu mới nhập lại không khớp.";
            } else {
                try {
                    accounts.changePassword(s, oldPw, newPw);
                    JOptionPane.showMessageDialog(parent, "Đổi mật khẩu thành công.", "Đổi mật khẩu",
                            JOptionPane.INFORMATION_MESSAGE);
                    return true;
                } catch (IllegalArgumentException | SecurityException ex) {
                    err = ex.getMessage();
                } catch (Exception ex) {
                    ex.printStackTrace();
                    err = "Không đổi được mật khẩu. Vui lòng thử lại.";
                }
            }
            JOptionPane.showMessageDialog(parent, err, "Đổi mật khẩu", JOptionPane.WARNING_MESSAGE);
        }
    }
}
