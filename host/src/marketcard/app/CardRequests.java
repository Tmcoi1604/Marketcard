package marketcard.app;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Yeu cau phat hanh the do nguoi dung gui qua backend (ApiServer).
 *
 * Luong xu ly:
 *  1. Nguoi dung gui thong tin + anh qua web/API -> ban ghi PENDING, nhan "ma yeu cau".
 *  2. Admin mo tab "Phat hanh the" tren may tram, chon yeu cau -> nap vao form -> phat hanh len the trang.
 *  3. Phat hanh thanh cong -> ISSUED (kem ma the). Admin co the tu choi -> REJECTED (kem ly do).
 *
 * Backend KHONG ghi the va KHONG sinh PIN: buoc ghi the bat buoc co dau doc + khoa bi mat admin
 * tai quay, PIN ban dau van sinh ngau nhien va chi hien 1 lan cho chu the nhu truoc.
 */
public class CardRequests {

    public static final String PENDING = "PENDING";
    public static final String ISSUED = "ISSUED";
    public static final String REJECTED = "REJECTED";

    public static final int MAX_NAME = 60;
    public static final int MAX_ADDRESS = 100;

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DOB = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern PHONE = Pattern.compile("0\\d{9,10}");
    private static final Pattern CODE = Pattern.compile("YC[A-Z0-9]{8}");
    /** Bo ky tu de doc, bo cac ky tu de nham (0/O, 1/I/L). */
    private static final char[] ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RNG = new SecureRandom();

    private final Connection conn;

    public static class Request {
        public long id;
        public String requestCode;
        public String customerCode;
        public String fullName;
        public String birthDate;
        public String phone;
        public String address;
        public byte[] photo;
        /** Co anh hay khong (danh sach khong tai anh). */
        public boolean hasPhoto;
        public String status;
        public String cardId;
        public String note;
        public String processedBy;
        public String createdAt;
        public String updatedAt;

        public CardInfo toCardInfo() {
            return new CardInfo(customerCode, fullName, nz(birthDate), nz(phone), nz(address));
        }
    }

    /** Loi du lieu dau vao (tra ve 400 cho client). */
    public static class ValidationException extends Exception {
        public ValidationException(String msg) {
            super(msg);
        }
    }

    /** Trung yeu cau dang cho (tra ve 409 cho client). */
    public static class DuplicateException extends Exception {
        public final String existingCode;

        public DuplicateException(String msg, String existingCode) {
            super(msg);
            this.existingCode = existingCode;
        }
    }

    public CardRequests(Database db) throws SQLException {
        this.conn = db.connection();
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS card_requests ("
                    + " id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " request_code TEXT UNIQUE NOT NULL,"
                    + " customer_code TEXT NOT NULL,"
                    + " full_name TEXT NOT NULL,"
                    + " birth_date TEXT,"
                    + " phone TEXT NOT NULL,"
                    + " address TEXT,"
                    + " photo BLOB,"
                    + " status TEXT NOT NULL DEFAULT 'PENDING',"   // PENDING | ISSUED | REJECTED
                    + " card_id TEXT,"
                    + " note TEXT,"
                    + " processed_by TEXT,"
                    + " created_at TEXT NOT NULL,"
                    + " updated_at TEXT NOT NULL)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_card_requests_status ON card_requests(status)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_card_requests_phone ON card_requests(phone)");
        }
    }

    // ===================== Tao yeu cau (backend) =====================

    /**
     * Kiem tra + chuan hoa du lieu, sinh ma yeu cau va ma khach hang, luu PENDING.
     * @param photo anh JPEG da nen (<= SmartCardWork.PHOTO_MAX) hoac null
     */
    public synchronized Request create(String fullName, String birthDate, String phone, String address,
                                       byte[] photo) throws ValidationException, DuplicateException, SQLException {
        fullName = clean(fullName);
        birthDate = clean(birthDate);
        phone = clean(phone).replace(" ", "").replace(".", "").replace("-", "");
        address = clean(address);

        if (fullName.isEmpty()) {
            throw new ValidationException("Vui lòng nhập họ và tên.");
        }
        if (fullName.length() > MAX_NAME) {
            throw new ValidationException("Họ tên tối đa " + MAX_NAME + " ký tự.");
        }
        if (!PHONE.matcher(phone).matches()) {
            throw new ValidationException("Số điện thoại không hợp lệ (10–11 chữ số, bắt đầu bằng 0).");
        }
        if (!birthDate.isEmpty()) {
            try {
                LocalDate d = LocalDate.parse(birthDate, DOB);
                if (d.isAfter(LocalDate.now()) || d.isBefore(LocalDate.now().minusYears(120))) {
                    throw new ValidationException("Ngày sinh không hợp lệ.");
                }
            } catch (DateTimeParseException e) {
                throw new ValidationException("Ngày sinh phải có dạng dd/MM/yyyy.");
            }
        }
        if (address.length() > MAX_ADDRESS) {
            throw new ValidationException("Địa chỉ tối đa " + MAX_ADDRESS + " ký tự.");
        }
        if (photo != null && photo.length > SmartCardWork.PHOTO_MAX) {
            throw new ValidationException("Ảnh quá lớn.");
        }

        String existing = findPendingCodeByPhone(phone);
        if (existing != null) {
            throw new DuplicateException("Số điện thoại này đã có yêu cầu đang chờ xử lý.", existing);
        }

        String customerCode = newCustomerCode();
        // Thong tin phai vua bo nho the (INFO_MAX = 224 byte)
        try {
            new CardInfo(customerCode, fullName, birthDate, phone, address).toBytes();
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }

        Request r = new Request();
        r.requestCode = newRequestCode();
        r.customerCode = customerCode;
        r.fullName = fullName;
        r.birthDate = birthDate;
        r.phone = phone;
        r.address = address;
        r.photo = photo;
        r.status = PENDING;
        r.createdAt = now();
        r.updatedAt = r.createdAt;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO card_requests(request_code, customer_code, full_name, birth_date, phone, address,"
                + " photo, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, r.requestCode);
            ps.setString(2, r.customerCode);
            ps.setString(3, r.fullName);
            ps.setString(4, r.birthDate);
            ps.setString(5, r.phone);
            ps.setString(6, r.address);
            if (photo == null) {
                ps.setNull(7, java.sql.Types.BLOB);
            } else {
                ps.setBytes(7, photo);
            }
            ps.setString(8, r.status);
            ps.setString(9, r.createdAt);
            ps.setString(10, r.updatedAt);
            ps.executeUpdate();
        }
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
            rs.next();
            r.id = rs.getLong(1);
        }
        return r;
    }

    /** Tra cuu trang thai: can ca ma yeu cau va SDT (chong do ma). */
    public synchronized Request findForCustomer(String requestCode, String phone) throws SQLException {
        String code = clean(requestCode).toUpperCase();
        String ph = clean(phone).replace(" ", "");
        if (!CODE.matcher(code).matches() || ph.isEmpty()) {
            return null;
        }
        Request r = findByCode(code);
        if (r == null || !r.phone.equals(ph)) {
            return null;
        }
        return r;
    }

    // ===================== Xu ly yeu cau (may tram admin) =====================

    public synchronized List<Request> listByStatus(String status) throws SQLException {
        List<Request> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT " + COLS + ", photo IS NOT NULL FROM card_requests WHERE status=? ORDER BY id")) {
            ps.setString(1, status);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Request r = read(rs, false);
                    r.hasPhoto = rs.getInt(14) == 1;
                    list.add(r);
                }
            }
        }
        return list;
    }

    /** Doc day du (kem anh) theo id. */
    public synchronized Request get(long id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT " + COLS + ", photo FROM card_requests WHERE id=?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs, true) : null;
            }
        }
    }

    /** Danh dau da phat hanh (chi khi dang PENDING). */
    public synchronized boolean markIssued(long id, String cardId, String admin) throws SQLException {
        return updateStatus(id, ISSUED, cardId, null, admin);
    }

    public synchronized boolean reject(long id, String reason, String admin) throws SQLException {
        return updateStatus(id, REJECTED, null, clean(reason), admin);
    }

    // ===================== Noi bo =====================

    private static final String COLS = "id, request_code, customer_code, full_name, birth_date, phone, address,"
            + " status, card_id, note, processed_by, created_at, updated_at";

    private boolean updateStatus(long id, String status, String cardId, String note, String admin)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE card_requests SET status=?, card_id=?, note=?, processed_by=?, updated_at=?"
                + " WHERE id=? AND status='PENDING'")) {
            ps.setString(1, status);
            ps.setString(2, cardId);
            ps.setString(3, note);
            ps.setString(4, admin);
            ps.setString(5, now());
            ps.setLong(6, id);
            return ps.executeUpdate() == 1;
        }
    }

    private Request findByCode(String code) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT " + COLS + " FROM card_requests WHERE request_code=?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs, false) : null;
            }
        }
    }

    private String findPendingCodeByPhone(String phone) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT request_code FROM card_requests WHERE phone=? AND status='PENDING' LIMIT 1")) {
            ps.setString(1, phone);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static Request read(ResultSet rs, boolean withPhoto) throws SQLException {
        Request r = new Request();
        r.id = rs.getLong(1);
        r.requestCode = rs.getString(2);
        r.customerCode = rs.getString(3);
        r.fullName = rs.getString(4);
        r.birthDate = rs.getString(5);
        r.phone = rs.getString(6);
        r.address = rs.getString(7);
        r.status = rs.getString(8);
        r.cardId = rs.getString(9);
        r.note = rs.getString(10);
        r.processedBy = rs.getString(11);
        r.createdAt = rs.getString(12);
        r.updatedAt = rs.getString(13);
        if (withPhoto) {
            r.photo = rs.getBytes(14);
            r.hasPhoto = r.photo != null;
        }
        return r;
    }

    private String newRequestCode() throws SQLException {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder("YC");
            for (int i = 0; i < 8; i++) {
                sb.append(ALPHABET[RNG.nextInt(ALPHABET.length)]);
            }
            String code = sb.toString();
            if (findByCode(code) == null) {
                return code;
            }
        }
        throw new SQLException("Không sinh được mã yêu cầu");
    }

    /** Ma KH dang KHyyMMddNNNN, khong trung voi khach hang da co lan yeu cau khac. */
    private String newCustomerCode() throws SQLException {
        String prefix = "KH" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        for (int attempt = 0; attempt < 50; attempt++) {
            String code = prefix + String.format("%04d", RNG.nextInt(10000));
            if (!exists("SELECT 1 FROM customers WHERE customer_code=?", code)
                    && !exists("SELECT 1 FROM card_requests WHERE customer_code=?", code)) {
                return code;
            }
        }
        throw new SQLException("Không sinh được mã khách hàng");
    }

    private boolean exists(String sql, String v) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, v);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String now() {
        return LocalDateTime.now().format(TS);
    }
}
