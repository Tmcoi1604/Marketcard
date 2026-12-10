package marketcard.app;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;

/** Hop thoai nhap ma PIN (chi nhan chu so, an ky tu). */
public final class PinDialog {

    private PinDialog() {
    }

    /** Tra ve PIN hoac null neu nguoi dung huy. */
    public static String ask(Component parent, String title, String message, CardStatus st) {
        while (true) {
            JPasswordField pf = Ui.pinField();
            focusOnShow(pf);
            JPanel p = new JPanel(new BorderLayout(0, 8));
            p.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
            String tries = "";
            if (st != null && st.issued) {
                tries = "<br><span style='color:#64748B'>Còn " + st.triesLeft + "/" + st.maxTries
                        + " lần thử trước khi thẻ bị khóa (chỉ quản trị viên mở được).</span>";
            }
            p.add(new JLabel("<html>" + message.replace("\n", "<br>") + tries + "</html>"), BorderLayout.NORTH);
            p.add(pf, BorderLayout.CENTER);
            int r = JOptionPane.showConfirmDialog(parent, p, title, JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                return null;
            }
            String pin = new String(pf.getPassword());
            if (pin.matches("\\d{4,8}")) {
                return pin;
            }
            JOptionPane.showMessageDialog(parent, "Mã PIN phải gồm 4-8 chữ số.", title, JOptionPane.WARNING_MESSAGE);
        }
    }

    /** Hop thoai doi PIN. Tra ve {pinCu, pinMoi} hoac null. */
    public static String[] askChange(Component parent) {
        while (true) {
            JPasswordField oldPf = Ui.pinField();
            JPasswordField newPf = Ui.pinField();
            JPasswordField cfPf = Ui.pinField();
            focusOnShow(oldPf);
            JPanel form = Ui.form();
            Ui.addRow(form, 0, "Mã PIN hiện tại", oldPf);
            Ui.addRow(form, 1, "Mã PIN mới (4-8 số)", newPf);
            Ui.addRow(form, 2, "Nhập lại PIN mới", cfPf);
            int r = JOptionPane.showConfirmDialog(parent, form, "Đổi mã PIN", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) {
                return null;
            }
            String o = new String(oldPf.getPassword());
            String n = new String(newPf.getPassword());
            String c = new String(cfPf.getPassword());
            String err = null;
            if (!o.matches("\\d{4,8}") || !n.matches("\\d{4,8}")) {
                err = "Mã PIN phải gồm 4-8 chữ số.";
            } else if (!n.equals(c)) {
                err = "PIN mới nhập lại không khớp.";
            } else if (n.equals(o)) {
                err = "PIN mới phải khác PIN hiện tại.";
            }
            if (err == null) {
                return new String[]{o, n};
            }
            JOptionPane.showMessageDialog(parent, err, "Đổi mã PIN", JOptionPane.WARNING_MESSAGE);
        }
    }

    /**
     * Hien ma PIN vua sinh cho chu the - DUY NHAT mot lan (PIN khong duoc luu o may tram,
     * tren the chi luu bang bam). Chi dong duoc khi da tick xac nhan da ghi lai PIN.
     */
    public static void showIssued(Component parent, String cardId, String holder, String pin) {
        showPin(parent, "Mã PIN của thẻ mới", "Thẻ <b>" + esc(cardId) + "</b> của <b>" + esc(holder)
                + "</b> đã được phát hành.<br>Mã PIN ban đầu do hệ thống sinh ngẫu nhiên:", pin);
    }

    /** Hien PIN moi sau khi admin dat lai PIN (chu the quen PIN). */
    public static void showReset(Component parent, String cardId, String holder, String pin) {
        showPin(parent, "Mã PIN mới", "Đã đặt lại mã PIN cho thẻ <b>" + esc(cardId) + "</b>"
                + (holder == null ? "" : " của <b>" + esc(holder) + "</b>")
                + ".<br>Mã PIN mới do hệ thống sinh ngẫu nhiên:", pin);
    }

    private static void showPin(Component parent, String title, String introHtml, String pin) {
        JLabel big = new JLabel(pin.replaceAll("(\\d)(?=\\d)", "$1 "), JLabel.CENTER);
        big.setFont(new Font(Font.MONOSPACED, Font.BOLD, 34));
        big.setForeground(Ui.PRIMARY);
        big.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Ui.PRIMARY, 2, true),
                BorderFactory.createEmptyBorder(10, 24, 10, 24)));
        JLabel info = new JLabel("<html><div style='width:340px'>" + introHtml + "</div></html>");
        JLabel warn = new JLabel("<html><div style='width:340px;color:#64748B'>"
                + "• Hãy giao mã này cho chủ thẻ. Mã chỉ hiển thị <b>một lần</b>, máy trạm không lưu lại.<br>"
                + "• Chủ thẻ nên đổi PIN ở tab <b>Tài khoản chủ thẻ → Đổi mã PIN</b>.</div></html>");
        JCheckBox ack = new JCheckBox("Chủ thẻ đã ghi nhớ / ghi lại mã PIN");
        JPanel p = new JPanel(new BorderLayout(0, 10));
        p.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        p.add(info, BorderLayout.NORTH);
        p.add(big, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.add(warn, BorderLayout.NORTH);
        south.add(ack, BorderLayout.SOUTH);
        p.add(south, BorderLayout.SOUTH);
        while (true) {
            JOptionPane.showMessageDialog(parent, p, title, JOptionPane.PLAIN_MESSAGE);
            if (ack.isSelected()) {
                return;
            }
            JOptionPane.showMessageDialog(parent, "Hãy xác nhận chủ thẻ đã ghi lại mã PIN.\n"
                    + "Sau khi đóng hộp thoại này, mã PIN sẽ không thể xem lại.",
                    title, JOptionPane.WARNING_MESSAGE);
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static void focusOnShow(JPasswordField pf) {
        pf.addAncestorListener(new AncestorListener() {
            @Override
            public void ancestorAdded(AncestorEvent e) {
                SwingUtilities.invokeLater(pf::requestFocusInWindow);
            }

            @Override
            public void ancestorRemoved(AncestorEvent e) {
            }

            @Override
            public void ancestorMoved(AncestorEvent e) {
            }
        });
    }
}
