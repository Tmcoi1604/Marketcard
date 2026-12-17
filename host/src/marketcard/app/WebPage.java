package marketcard.app;

/** Trang web dang ky tao the + tra cuu trang thai (do ApiServer phuc vu tai "/"). */
final class WebPage {

    private WebPage() {
    }

    static final String HTML = """
<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<link rel="icon" href="data:,">
<title>MarketCard – Đăng ký thẻ thanh toán siêu thị</title>
<style>
  :root { --p:#0E7C66; --pd:#095C4C; --bg:#F1F5F4; --bd:#DCE3E1; --tx:#1E293B; --mut:#64748B; --err:#DC2626; --ok:#16A34A; }
  * { box-sizing: border-box; }
  body { margin:0; font-family: "Segoe UI", system-ui, sans-serif; background:var(--bg); color:var(--tx); }
  header { background:linear-gradient(90deg,var(--pd),var(--p)); color:#fff; padding:22px 24px; }
  header h1 { margin:0; font-size:24px; letter-spacing:1px; }
  header p { margin:4px 0 0; color:#D1FAE5; }
  main { max-width:980px; margin:24px auto; padding:0 16px; display:grid; grid-template-columns: 1.4fr 1fr; gap:20px; }
  @media (max-width:820px) { main { grid-template-columns:1fr; } }
  .card { background:#fff; border:1px solid var(--bd); border-radius:12px; padding:20px; }
  .card h2 { margin:0 0 14px; font-size:18px; color:var(--pd); }
  label { display:block; font-weight:600; font-size:14px; margin:12px 0 4px; }
  label small { font-weight:400; color:var(--mut); }
  input[type=text], input[type=tel], input[type=date] { width:100%; padding:9px 11px; border:1px solid var(--bd); border-radius:8px; font:inherit; }
  input:focus { outline:2px solid #99D5C9; border-color:var(--p); }
  .row { display:flex; gap:16px; align-items:flex-start; }
  .row > div { flex:1; }
  .photo { width:120px; height:150px; border:1px dashed var(--bd); border-radius:8px; display:flex; align-items:center; justify-content:center; color:var(--mut); font-size:13px; overflow:hidden; background:#FAFCFB; }
  .photo img { width:100%; height:100%; object-fit:cover; }
  button { margin-top:16px; background:var(--p); color:#fff; border:0; border-radius:8px; padding:11px 18px; font:inherit; font-weight:600; cursor:pointer; }
  button:hover { background:var(--pd); }
  button:disabled { opacity:.6; cursor:wait; }
  .msg { margin-top:14px; padding:12px 14px; border-radius:8px; font-size:14px; display:none; white-space:pre-line; }
  .msg.err { display:block; background:#FEF2F2; color:var(--err); border:1px solid #FECACA; }
  .msg.ok { display:block; background:#F0FDF4; color:#14532D; border:1px solid #BBF7D0; }
  .code { font-family: Consolas, monospace; font-size:22px; font-weight:700; letter-spacing:2px; color:var(--pd); }
  .note { color:var(--mut); font-size:13px; line-height:1.5; }
  .badge { display:inline-block; padding:2px 10px; border-radius:999px; font-size:13px; font-weight:600; }
  .b-PENDING { background:#FEF3C7; color:#92400E; } .b-ISSUED { background:#DCFCE7; color:#166534; } .b-REJECTED { background:#FEE2E2; color:#991B1B; }
</style>
</head>
<body>
<header>
  <h1>MARKETCARD</h1>
  <p>Đăng ký thẻ thanh toán siêu thị thông minh</p>
</header>
<main>
  <section class="card">
    <h2>Đăng ký tạo thẻ</h2>
    <form id="f" autocomplete="on">
      <div class="row">
        <div>
          <label for="fullName">Họ và tên *</label>
          <input type="text" id="fullName" maxlength="60" required>
          <label for="birthDate">Ngày sinh</label>
          <input type="date" id="birthDate">
          <label for="phone">Số điện thoại *</label>
          <input type="tel" id="phone" maxlength="13" placeholder="0912345678" required>
        </div>
        <div style="flex:0 0 130px">
          <label>Ảnh chân dung</label>
          <div class="photo" id="pv">Chưa có ảnh</div>
          <input type="file" id="photo" accept="image/*" style="margin-top:6px;width:130px;font-size:12px">
        </div>
      </div>
      <label for="address">Địa chỉ <small>(tối đa 100 ký tự)</small></label>
      <input type="text" id="address" maxlength="100">
      <button type="submit" id="btn">Gửi yêu cầu tạo thẻ</button>
      <div class="msg" id="out"></div>
    </form>
    <p class="note">Thông tin cá nhân và ảnh sẽ được <b>mã hóa AES</b> khi ghi lên thẻ. Mã PIN ban đầu được sinh ngẫu nhiên
      và chỉ trao trực tiếp cho bạn tại quầy – hệ thống không bao giờ gửi PIN qua mạng.</p>
  </section>

  <section class="card">
    <h2>Tra cứu yêu cầu</h2>
    <form id="q">
      <label for="qcode">Mã yêu cầu</label>
      <input type="text" id="qcode" placeholder="YCxxxxxxxx" maxlength="10" required>
      <label for="qphone">Số điện thoại đã đăng ký</label>
      <input type="tel" id="qphone" maxlength="13" required>
      <button type="submit" id="qbtn">Tra cứu</button>
      <div class="msg" id="qout"></div>
    </form>
    <p class="note">Sau khi gửi yêu cầu, hãy mang <b>giấy tờ tùy thân</b> và <b>mã yêu cầu</b> đến quầy dịch vụ khách hàng.
      Nhân viên quản trị sẽ phát hành thẻ và giao mã PIN cho bạn.</p>
  </section>
</main>
<script>
const $ = id => document.getElementById(id);
let photoData = null;

function show(el, ok, html) { el.className = 'msg ' + (ok ? 'ok' : 'err'); el.innerHTML = html; }
function esc(s) { return String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }

// Thu nho anh ngay tren trinh duyet (toi da 480px) truoc khi gui; server se nen lai ve 120x150 cho the.
$('photo').addEventListener('change', e => {
  const file = e.target.files[0];
  photoData = null; $('pv').textContent = 'Chưa có ảnh';
  if (!file) return;
  if (file.size > 15 * 1024 * 1024) { alert('Ảnh quá lớn (tối đa 15 MB).'); e.target.value = ''; return; }
  const url = URL.createObjectURL(file);
  const img = new Image();
  img.onload = () => {
    const s = Math.min(1, 480 / Math.max(img.width, img.height));
    const c = document.createElement('canvas');
    c.width = Math.round(img.width * s); c.height = Math.round(img.height * s);
    const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, c.width, c.height);
    g.drawImage(img, 0, 0, c.width, c.height);
    photoData = c.toDataURL('image/jpeg', 0.85);
    $('pv').innerHTML = ''; const p = new Image(); p.src = photoData; $('pv').appendChild(p);
    URL.revokeObjectURL(url);
  };
  img.onerror = () => { alert('Không đọc được file ảnh.'); URL.revokeObjectURL(url); };
  img.src = url;
});

function toDmy(iso) { if (!iso) return ''; const [y, m, d] = iso.split('-'); return d + '/' + m + '/' + y; }

$('f').addEventListener('submit', async e => {
  e.preventDefault();
  const btn = $('btn'), out = $('out');
  btn.disabled = true;
  try {
    const res = await fetch('/api/card-requests', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ fullName: $('fullName').value, birthDate: toDmy($('birthDate').value),
        phone: $('phone').value, address: $('address').value, photo: photoData })
    });
    const j = await res.json();
    if (!res.ok) { show(out, false, esc(j.error || 'Có lỗi xảy ra.')); return; }
    show(out, true, 'Đã gửi yêu cầu thành công!<br>Mã yêu cầu của bạn:<br><span class="code">' + esc(j.requestCode)
      + '</span><br>Mã khách hàng: <b>' + esc(j.customerCode) + '</b><br><br>' + esc(j.message));
    $('qcode').value = j.requestCode; $('qphone').value = $('phone').value;
    $('f').reset(); photoData = null; $('pv').textContent = 'Chưa có ảnh';
  } catch (err) {
    show(out, false, 'Không kết nối được máy chủ.');
  } finally { btn.disabled = false; }
});

$('q').addEventListener('submit', async e => {
  e.preventDefault();
  const btn = $('qbtn'), out = $('qout');
  btn.disabled = true;
  try {
    const code = $('qcode').value.trim().toUpperCase();
    const res = await fetch('/api/card-requests/' + encodeURIComponent(code) + '?phone=' + encodeURIComponent($('qphone').value.trim()));
    const j = await res.json();
    if (!res.ok) { show(out, false, esc(j.error || 'Có lỗi xảy ra.')); return; }
    let html = '<b>' + esc(j.fullName) + '</b> (' + esc(j.customerCode) + ')<br>Trạng thái: <span class="badge b-' + esc(j.status) + '">'
      + esc(j.statusText) + '</span><br>Gửi lúc: ' + esc(j.createdAt) + '<br>Cập nhật: ' + esc(j.updatedAt);
    if (j.cardId) html += '<br>Mã thẻ: <b>' + esc(j.cardId) + '</b>';
    if (j.status === 'REJECTED') html += '<br>Lý do: ' + esc(j.reason || '—');
    show(out, j.status !== 'REJECTED', html);
  } catch (err) {
    show(out, false, 'Không kết nối được máy chủ.');
  } finally { btn.disabled = false; }
});
</script>
</body>
</html>
""";
}
