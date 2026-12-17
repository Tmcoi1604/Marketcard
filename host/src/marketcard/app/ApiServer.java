package marketcard.app;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Backend HTTP cho nguoi dung tu dang ky tao the (dung com.sun.net.httpserver co san trong JDK).
 *
 * <pre>
 * GET  /                                   trang web dang ky + tra cuu
 * GET  /api/health                         kiem tra server
 * POST /api/card-requests                  tao yeu cau phat hanh the (JSON)
 * GET  /api/card-requests/{ma}?phone=...   tra cuu trang thai yeu cau
 * </pre>
 */
public class ApiServer {

    /** Gioi han kich thuoc body (anh goc gui len, truoc khi server nen lai). */
    static final int MAX_BODY = 2 * 1024 * 1024;
    /** Moi IP toi da RATE_MAX yeu cau tao the thanh cong trong RATE_WINDOW_MS. */
    static final int RATE_MAX = 5;
    static final long RATE_WINDOW_MS = 10 * 60 * 1000L;

    private final CardRequests requests;
    private final HttpServer server;
    private final ExecutorService pool;
    private final Map<String, Deque<Long>> rate = new ConcurrentHashMap<>();

    public ApiServer(CardRequests requests, String host, int port) throws IOException {
        this.requests = requests;
        this.server = HttpServer.create(new InetSocketAddress(host, port), 0);
        this.pool = Executors.newFixedThreadPool(4);
        server.setExecutor(pool);
        server.createContext("/", this::handleRoot);
        server.createContext("/api/health", ex -> {
            if (preflight(ex)) {
                return;
            }
            send(ex, 200, Json.obj().put("status", "ok").put("service", "MarketCard API").toString());
        });
        server.createContext("/api/card-requests", this::handleRequests);
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(1);
        pool.shutdownNow();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    // ===================== Handlers =====================

    private void handleRoot(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            if (!"GET".equals(ex.getRequestMethod())) {
                error(ex, 405, "Phương thức không được hỗ trợ.");
                return;
            }
            if (!"/".equals(path) && !"/index.html".equals(path)) {
                error(ex, 404, "Không tìm thấy.");
                return;
            }
            byte[] body = WebPage.HTML.getBytes(StandardCharsets.UTF_8);
            Headers h = ex.getResponseHeaders();
            h.set("Content-Type", "text/html; charset=utf-8");
            h.set("X-Content-Type-Options", "nosniff");
            h.set("X-Frame-Options", "DENY");
            h.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data: blob:; "
                    + "style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'");
            ex.sendResponseHeaders(200, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        } finally {
            ex.close();
        }
    }

    private void handleRequests(HttpExchange ex) throws IOException {
        try {
            if (preflight(ex)) {
                return;
            }
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            if (path.equals("/api/card-requests") || path.equals("/api/card-requests/")) {
                if ("POST".equals(method)) {
                    create(ex);
                } else {
                    error(ex, 405, "Dùng POST để tạo yêu cầu.");
                }
                return;
            }
            String code = path.substring("/api/card-requests/".length());
            if (code.isEmpty() || code.contains("/")) {
                error(ex, 404, "Không tìm thấy.");
                return;
            }
            if (!"GET".equals(method)) {
                error(ex, 405, "Dùng GET để tra cứu yêu cầu.");
                return;
            }
            lookup(ex, code, query(ex).get("phone"));
        } catch (Exception e) {
            e.printStackTrace();
            error(ex, 500, "Lỗi máy chủ. Vui lòng thử lại sau.");
        } finally {
            ex.close();
        }
    }

    private void create(HttpExchange ex) throws Exception {
        String ct = ex.getRequestHeaders().getFirst("Content-Type");
        if (ct == null || !ct.toLowerCase().startsWith("application/json")) {
            error(ex, 415, "Content-Type phải là application/json.");
            return;
        }
        String ip = ex.getRemoteAddress().getAddress().getHostAddress();
        if (!allow(ip)) {
            error(ex, 429, "Bạn gửi quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.");
            return;
        }
        byte[] raw = readBody(ex);
        if (raw == null) {
            error(ex, 413, "Dữ liệu gửi lên quá lớn (tối đa " + (MAX_BODY / 1024 / 1024) + " MB).");
            return;
        }
        Map<String, String> in;
        try {
            in = Json.parseObject(new String(raw, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            error(ex, 400, "Dữ liệu JSON không hợp lệ.");
            return;
        }

        byte[] photo = null;
        String photoB64 = in.get("photo");
        if (photoB64 != null && !photoB64.isBlank()) {
            int comma = photoB64.indexOf(',');
            if (photoB64.startsWith("data:") && comma > 0) {
                photoB64 = photoB64.substring(comma + 1);     // bo tien to data:image/...;base64,
            }
            try {
                byte[] img = Base64.getMimeDecoder().decode(photoB64);
                photo = Ui.compressPhoto(img, SmartCardWork.PHOTO_MAX);
            } catch (IllegalArgumentException e) {
                error(ex, 400, "Ảnh không đúng định dạng base64.");
                return;
            } catch (Exception e) {
                error(ex, 400, "Ảnh không hợp lệ: " + e.getMessage());
                return;
            }
        }

        try {
            CardRequests.Request r = requests.create(in.get("fullName"), in.get("birthDate"), in.get("phone"),
                    in.get("address"), photo);
            record(ip);
            send(ex, 201, Json.obj()
                    .put("requestCode", r.requestCode)
                    .put("customerCode", r.customerCode)
                    .put("status", r.status)
                    .put("statusText", statusText(r.status))
                    .put("hasPhoto", photo != null)
                    .put("createdAt", r.createdAt)
                    .put("message", "Đã nhận yêu cầu. Hãy mang giấy tờ tùy thân và mã yêu cầu đến quầy dịch vụ"
                            + " khách hàng để nhận thẻ và mã PIN.")
                    .toString());
        } catch (CardRequests.ValidationException e) {
            error(ex, 400, e.getMessage());
        } catch (CardRequests.DuplicateException e) {
            // Khong tra lai ma yeu cau cu (tranh lo thong tin cho nguoi biet SDT)
            error(ex, 409, e.getMessage() + " Hãy tra cứu bằng mã yêu cầu đã nhận trước đó.");
        }
    }

    private void lookup(HttpExchange ex, String code, String phone) throws Exception {
        if (phone == null || phone.isBlank()) {
            error(ex, 400, "Cần tham số phone (số điện thoại đã đăng ký).");
            return;
        }
        CardRequests.Request r = requests.findForCustomer(code, phone);
        if (r == null) {
            error(ex, 404, "Không tìm thấy yêu cầu với mã và số điện thoại này.");
            return;
        }
        Json.Builder b = Json.obj()
                .put("requestCode", r.requestCode)
                .put("customerCode", r.customerCode)
                .put("fullName", r.fullName)
                .put("status", r.status)
                .put("statusText", statusText(r.status))
                .put("createdAt", r.createdAt)
                .put("updatedAt", r.updatedAt);
        if (CardRequests.ISSUED.equals(r.status)) {
            b.put("cardId", r.cardId);
        }
        if (CardRequests.REJECTED.equals(r.status)) {
            b.put("reason", r.note == null ? "" : r.note);
        }
        send(ex, 200, b.toString());
    }

    static String statusText(String s) {
        switch (s) {
            case CardRequests.PENDING: return "Đang chờ phát hành tại quầy";
            case CardRequests.ISSUED: return "Đã phát hành thẻ";
            case CardRequests.REJECTED: return "Bị từ chối";
            default: return s;
        }
    }

    // ===================== Tien ich =====================

    /** Con duoc tao yeu cau khong (chi dem cac lan tao THANH CONG, nhap sai khong bi tinh). */
    private boolean allow(String ip) {
        Deque<Long> q = rate.get(ip);
        if (q == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > RATE_WINDOW_MS) {
                q.pollFirst();
            }
            return q.size() < RATE_MAX;
        }
    }

    private void record(String ip) {
        if (rate.size() > 10_000) {
            rate.clear();   // tranh bang dem phinh to vo han
        }
        Deque<Long> q = rate.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (q) {
            q.addLast(System.currentTimeMillis());
        }
    }

    /** Doc body, tra ve null neu vuot MAX_BODY. */
    private static byte[] readBody(HttpExchange ex) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        try (InputStream in = ex.getRequestBody()) {
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > MAX_BODY) {
                    return null;
                }
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> m = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null) {
            return m;
        }
        for (String part : q.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                m.put(URLDecoder.decode(part.substring(0, eq), StandardCharsets.UTF_8),
                        URLDecoder.decode(part.substring(eq + 1), StandardCharsets.UTF_8));
            }
        }
        return m;
    }

    /** CORS: cho phep frontend khac (vd app di dong / web rieng) goi API. */
    private static boolean preflight(HttpExchange ex) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", "*");
        h.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equals(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return true;
        }
        return false;
    }

    private static void error(HttpExchange ex, int code, String msg) throws IOException {
        send(ex, code, Json.obj().put("error", msg).toString());
    }

    private static void send(HttpExchange ex, int code, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "application/json; charset=utf-8");
        h.set("Cache-Control", "no-store");
        h.set("X-Content-Type-Options", "nosniff");
        ex.sendResponseHeaders(code, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }
}
