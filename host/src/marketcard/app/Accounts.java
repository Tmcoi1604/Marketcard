package marketcard.app;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Tai khoan dang nhap phan mem va PHAN QUYEN (admin / user).
 *
 * - Vai tro duoc xac dinh tu dong theo tai khoan dang nhap.
 * - Mat khau luu dang PBKDF2-HMAC-SHA256 (co salt), khong luu mat khau ro.
 * - Cap khoa RSA-1024 cua QUAN TRI VIEN: khoa cong khai luu ro (de nap vao the khi phat hanh);
 *   khoa bi mat chi luu dang MA HOA AES-256-GCM bang khoa sinh tu mat khau cua tung admin.
 *   => tai khoan user (ke ca khi doc truc tiep file CSDL) khong co khoa bi mat,
 *      nen khong the ky lenh mo khoa the.
 */
public final class Accounts {

    public enum Role {
        ADMIN("Quản trị viên"),
        USER("Nhân viên");

        public final String label;

        Role(String label) {
            this.label = label;
        }
    }

    /** Phien dang nhap hien tai. */
    public static final class Session {
        public final String username;
        public final String fullName;
        public final Role role;
        public final boolean mustChangePassword;
        /** Khoa bi mat admin (chi co khi role = ADMIN). */
        final PrivateKey adminKey;

        Session(String username, String fullName, Role role, boolean mustChange, PrivateKey adminKey) {
            this.username = username;
            this.fullName = fullName;
            this.role = role;
            this.mustChangePassword = mustChange;
            this.adminKey = adminKey;
        }

        public boolean isAdmin() {
            return role == Role.ADMIN && adminKey != null;
        }
    }

    public static final class Account {
        public String username;
        public String fullName;
        public Role role;
        public String createdAt;
    }

    public static final class AuditRow {
        public String createdAt;
        public String username;
        public String action;
        public String cardId;
        public String detail;
    }

    /** Tai khoan mac dinh tao o lan chay dau tien (bat buoc doi mat khau khi dang nhap lan dau). */
    public static final String DEFAULT_ADMIN = "admin";
    public static final String DEFAULT_ADMIN_PASSWORD = "admin123";
    public static final String DEFAULT_USER = "nhanvien";
    public static final String DEFAULT_USER_PASSWORD = "nhanvien123";

    public static final int MIN_PASSWORD = 6;
    private static final int PBKDF2_ITERATIONS = 100_000;
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Connection conn;
    private final SecureRandom random = new SecureRandom();

    public Accounts(Database db) throws Exception {
        this.conn = db.connection();
        createSchema();
        seed();
    }

    private void createSchema() throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS users ("
                    + " username TEXT PRIMARY KEY,"
                    + " full_name TEXT NOT NULL,"
                    + " role TEXT NOT NULL CHECK (role IN ('ADMIN','USER')),"
                    + " pw_salt BLOB NOT NULL,"
                    + " pw_hash BLOB NOT NULL,"
                    + " key_salt BLOB,"                 // chi admin: boc khoa bi mat admin
                    + " key_iv BLOB,"
                    + " key_enc BLOB,"
                    + " must_change INTEGER NOT NULL DEFAULT 0,"
                    + " created_at TEXT NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS admin_key ("
                    + " id INTEGER PRIMARY KEY CHECK (id = 1),"
                    + " public_key BLOB NOT NULL)");
            st.execute("CREATE TABLE IF NOT EXISTS audit_log ("
                    + " id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + " username TEXT NOT NULL,"
                    + " action TEXT NOT NULL,"
                    + " card_id TEXT,"
                    + " detail TEXT,"
                    + " created_at TEXT NOT NULL)");
        }
    }

    /** Lan chay dau: sinh cap khoa admin + tao 2 tai khoan mac dinh. */
    private void seed() throws Exception {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(1024);   // the Java Card chi ho tro RSA-1024 (modulus 128 byte)
        KeyPair kp = g.generateKeyPair();
        boolean auto = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR REPLACE INTO admin_key(id, public_key) VALUES (1, ?)")) {
                ps.setBytes(1, kp.getPublic().getEncoded());
                ps.executeUpdate();
            }
            insertUser(DEFAULT_ADMIN, "Quản trị viên", Role.ADMIN, DEFAULT_ADMIN_PASSWORD, kp.getPrivate(), true);
            insertUser(DEFAULT_USER, "Nhân viên thu ngân", Role.USER, DEFAULT_USER_PASSWORD, null, true);
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(auto);
        }
    }

    // ===================== Dang nhap =====================

    public Session login(String username, String password) throws Exception {
        Session s = check(username, password);
        audit(s.username, "LOGIN", null, "Đăng nhập (" + s.role.label + ")");
        return s;
    }

    private Session check(String username, String password) throws Exception {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT full_name, role, pw_salt, pw_hash, key_salt, key_iv, key_enc, must_change"
                        + " FROM users WHERE username = ?")) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    hash(password, new byte[16]);   // cung thoi gian xu ly, khong lo tai khoan ton tai
                    throw new SecurityException("Sai tên đăng nhập hoặc mật khẩu.");
                }
                byte[] expected = rs.getBytes("pw_hash");
                if (!MessageDigest.isEqual(expected, hash(password, rs.getBytes("pw_salt")))) {
                    throw new SecurityException("Sai tên đăng nhập hoặc mật khẩu.");
                }
                Role role = Role.valueOf(rs.getString("role"));
                PrivateKey key = null;
                if (role == Role.ADMIN) {
                    key = unwrap(password, rs.getBytes("key_salt"), rs.getBytes("key_iv"), rs.getBytes("key_enc"));
                }
                return new Session(username.trim(), rs.getString("full_name"), role,
                        rs.getInt("must_change") != 0, key);
            }
        }
    }

    public void changePassword(Session s, String oldPw, String newPw) throws Exception {
        checkPassword(newPw);
        if (newPw.equals(oldPw)) {
            throw new IllegalArgumentException("Mật khẩu mới phải khác mật khẩu cũ.");
        }
        try {
            check(s.username, oldPw);   // xac minh mat khau cu
        } catch (SecurityException e) {
            throw new SecurityException("Mật khẩu hiện tại không đúng.");
        }
        byte[] salt = randomBytes(16);
        String sql = "UPDATE users SET pw_salt=?, pw_hash=?, key_salt=?, key_iv=?, key_enc=?, must_change=0"
                + " WHERE username=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBytes(1, salt);
            ps.setBytes(2, hash(newPw, salt));
            if (s.role == Role.ADMIN) {
                byte[][] w = wrap(newPw, s.adminKey);
                ps.setBytes(3, w[0]);
                ps.setBytes(4, w[1]);
                ps.setBytes(5, w[2]);
            } else {
                ps.setBytes(3, null);
                ps.setBytes(4, null);
                ps.setBytes(5, null);
            }
            ps.setString(6, s.username);
            ps.executeUpdate();
        }
        audit(s.username, "CHANGE_PASSWORD", null, "Đổi mật khẩu");
    }

    // ===================== Quan ly tai khoan (chi admin) =====================

    public void createAccount(Session by, String username, String fullName, String password, Role role)
            throws Exception {
        requireAdmin(by);
        username = username.trim();
        if (!username.matches("[A-Za-z0-9_.]{3,32}")) {
            throw new IllegalArgumentException("Tên đăng nhập gồm 3-32 ký tự chữ, số, '_' hoặc '.'.");
        }
        if (fullName.isBlank()) {
            throw new IllegalArgumentException("Vui lòng nhập họ tên.");
        }
        checkPassword(password);
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM users WHERE username=?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalArgumentException("Tên đăng nhập đã tồn tại.");
                }
            }
        }
        insertUser(username, fullName.trim(), role, password, role == Role.ADMIN ? by.adminKey : null, true);
        audit(by.username, "CREATE_ACCOUNT", null, "Tạo tài khoản " + username + " (" + role.label + ")");
    }

    public void deleteAccount(Session by, String username) throws Exception {
        requireAdmin(by);
        if (username.equals(by.username)) {
            throw new IllegalArgumentException("Không thể xóa tài khoản đang đăng nhập.");
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE username=?")) {
            ps.setString(1, username);
            ps.executeUpdate();
        }
        audit(by.username, "DELETE_ACCOUNT", null, "Xóa tài khoản " + username);
    }

    public List<Account> listAccounts() throws SQLException {
        List<Account> list = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT username, full_name, role, created_at FROM users ORDER BY role, username")) {
            while (rs.next()) {
                Account a = new Account();
                a.username = rs.getString(1);
                a.fullName = rs.getString(2);
                a.role = Role.valueOf(rs.getString(3));
                a.createdAt = rs.getString(4);
                list.add(a);
            }
        }
        return list;
    }

    // ===================== Khoa admin & mo khoa the =====================

    /** Khoa cong khai admin - nap vao the khi phat hanh. */
    public RSAPublicKey adminPublicKey() throws Exception {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT public_key FROM admin_key WHERE id = 1")) {
            if (!rs.next()) {
                throw new IllegalStateException("Chưa có khóa quản trị viên trong CSDL.");
            }
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(rs.getBytes(1)));
        }
    }

    /** Mo khoa the - chi admin (co khoa bi mat) moi goi duoc. */
    public void unlockCard(Session by, SmartCardWork card, String cardId) throws Exception {
        requireAdmin(by);
        card.adminUnlock(cardId, by.adminKey);
        audit(by.username, "UNLOCK_CARD", cardId, "Mở khóa thẻ bị khóa do nhập sai PIN");
    }

    /** Dat lai PIN cho chu the quen PIN - chi admin. PIN moi khong ghi vao nhat ky. */
    public void resetPin(Session by, SmartCardWork card, String cardId, java.security.PublicKey cardPub,
                         String newPin) throws Exception {
        requireAdmin(by);
        if (cardPub == null) {
            throw new IllegalStateException("Thẻ chưa đăng ký trong CSDL (thiếu khóa công khai của thẻ).");
        }
        card.adminResetPin(cardId, cardPub, by.adminKey, newPin);
        audit(by.username, "RESET_PIN", cardId, "Đặt lại mã PIN (chủ thẻ quên PIN)");
    }

    public void audit(String username, String action, String cardId, String detail) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO audit_log(username, action, card_id, detail, created_at) VALUES (?,?,?,?,?)")) {
            ps.setString(1, username);
            ps.setString(2, action);
            ps.setString(3, cardId);
            ps.setString(4, detail);
            ps.setString(5, LocalDateTime.now().format(TS));
            ps.executeUpdate();
        } catch (SQLException ignored) {
            // nhat ky khong duoc lam hong thao tac chinh
        }
    }

    public List<AuditRow> auditLog(int limit) throws SQLException {
        List<AuditRow> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT created_at, username, action, card_id, detail FROM audit_log ORDER BY id DESC LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    AuditRow r = new AuditRow();
                    r.createdAt = rs.getString(1);
                    r.username = rs.getString(2);
                    r.action = rs.getString(3);
                    r.cardId = rs.getString(4);
                    r.detail = rs.getString(5);
                    list.add(r);
                }
            }
        }
        return list;
    }

    // ===================== Noi bo =====================

    private static void requireAdmin(Session s) {
        if (s == null || !s.isAdmin()) {
            throw new SecurityException("Chỉ quản trị viên (admin) mới được thực hiện thao tác này.");
        }
    }

    private static void checkPassword(String pw) {
        if (pw == null || pw.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("Mật khẩu phải có ít nhất " + MIN_PASSWORD + " ký tự.");
        }
    }

    private void insertUser(String username, String fullName, Role role, String password, PrivateKey adminKey,
                            boolean mustChange) throws Exception {
        byte[] salt = randomBytes(16);
        byte[][] w = role == Role.ADMIN ? wrap(password, adminKey) : new byte[3][];
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO users(username, full_name, role, pw_salt, pw_hash, key_salt, key_iv, key_enc,"
                        + " must_change, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, username);
            ps.setString(2, fullName);
            ps.setString(3, role.name());
            ps.setBytes(4, salt);
            ps.setBytes(5, hash(password, salt));
            ps.setBytes(6, w[0]);
            ps.setBytes(7, w[1]);
            ps.setBytes(8, w[2]);
            ps.setInt(9, mustChange ? 1 : 0);
            ps.setString(10, LocalDateTime.now().format(TS));
            ps.executeUpdate();
        }
    }

    private static byte[] pbkdf2(String password, byte[] salt, int bits) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, bits);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] hash(String password, byte[] salt) throws GeneralSecurityException {
        return pbkdf2(password, salt, 256);
    }

    /** Boc khoa bi mat admin: AES-256-GCM, khoa = PBKDF2(mat khau, key_salt). Tra ve {salt, iv, enc}. */
    private byte[][] wrap(String password, PrivateKey key) throws GeneralSecurityException {
        if (key == null) {
            throw new IllegalStateException("Thiếu khóa bí mật quản trị viên.");
        }
        byte[] salt = randomBytes(16);
        byte[] iv = randomBytes(12);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(pbkdf2(password, salt, 256), "AES"),
                new GCMParameterSpec(128, iv));
        c.updateAAD("marketcard-admin-key".getBytes(StandardCharsets.US_ASCII));
        return new byte[][]{salt, iv, c.doFinal(key.getEncoded())};
    }

    private static PrivateKey unwrap(String password, byte[] salt, byte[] iv, byte[] enc) throws Exception {
        if (salt == null || iv == null || enc == null) {
            throw new SecurityException("Tài khoản quản trị viên không có khóa mở thẻ.");
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(pbkdf2(password, salt, 256), "AES"),
                new GCMParameterSpec(128, iv));
        c.updateAAD("marketcard-admin-key".getBytes(StandardCharsets.US_ASCII));
        byte[] der = c.doFinal(enc);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private byte[] randomBytes(int n) {
        byte[] b = new byte[n];
        random.nextBytes(b);
        return b;
    }
}
