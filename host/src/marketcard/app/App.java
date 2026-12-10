package marketcard.app;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Diem khoi chay phan mem may tram MarketCard. */
public class App {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            Database db;
            Accounts accounts;
            try {
                db = new Database("data/marketcard.db");
                accounts = new Accounts(db);
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(null, "Không thể khởi động ứng dụng. Vui lòng thử lại sau.",
                        "MarketCard", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
                return;
            }
            startSession(db, accounts);
        });
    }

    /** Dang nhap -> mo cua so chinh theo vai tro; dang xuat -> quay lai man hinh dang nhap. */
    static void startSession(Database db, Accounts accounts) {
        Accounts.Session session = LoginDialog.show(accounts);
        if (session == null) {
            db.close();
            System.exit(0);
            return;
        }
        new MainFrame(db, accounts, session, () -> startSession(db, accounts)).setVisible(true);
    }
}
