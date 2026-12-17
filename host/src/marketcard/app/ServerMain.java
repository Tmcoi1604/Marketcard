package marketcard.app;

/**
 * Chay backend dang ky the doc lap (khong mo giao dien Swing).
 *
 * <pre>
 *   java -cp "out;lib/*" marketcard.app.ServerMain [--port 8080] [--host 0.0.0.0] [--db data/marketcard.db]
 * </pre>
 *
 * Backend va phan mem quay thu ngan dung chung file CSDL SQLite, nen yeu cau nguoi dung gui len
 * se hien ngay o tab "Phat hanh the" cua tai khoan admin.
 */
public class ServerMain {

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        int port = 8080;
        String host = "0.0.0.0";
        String dbPath = "data/marketcard.db";
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            String v = i + 1 < args.length ? args[i + 1] : null;
            switch (a) {
                case "--port": port = Integer.parseInt(v); i++; break;
                case "--host": host = v; i++; break;
                case "--db": dbPath = v; i++; break;
                case "-h": case "--help":
                    System.out.println("Dung: ServerMain [--port 8080] [--host 0.0.0.0] [--db data/marketcard.db]");
                    return;
                default:
                    System.err.println("Tham so khong hop le: " + a);
                    System.exit(2);
            }
        }

        Database db = new Database(dbPath);
        CardRequests requests = new CardRequests(db);
        ApiServer api = new ApiServer(requests, host, port);
        api.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            api.stop();
            db.close();
        }));
        String shown = "0.0.0.0".equals(host) ? "localhost" : host;
        System.out.println("MarketCard backend dang chay: http://" + shown + ":" + api.port() + "/");
        System.out.println("  POST /api/card-requests             tao yeu cau phat hanh the");
        System.out.println("  GET  /api/card-requests/{ma}?phone= tra cuu trang thai");
        System.out.println("Nhan Ctrl+C de dung.");
    }
}
