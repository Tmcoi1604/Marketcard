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
            try {
                db = new Database("data/marketcard.db");
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(null, "Không thể khởi động ứng dụng. Vui lòng thử lại sau.",
                        "MarketCard", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
                return;
            }
            new MainFrame(db).setVisible(true);
        });
    }
}
