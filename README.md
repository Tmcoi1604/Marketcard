# MarketCard – Thẻ thanh toán siêu thị dùng Smart Card (Java Card)

Project môn Smart Card: xây dựng **thẻ thanh toán siêu thị** gồm 2 phần:

| Phần | Thư mục | Công nghệ |
|---|---|---|
| Applet chạy trên thẻ | [applet/src/marketcard/MarketCardApplet.java](applet/src/marketcard/MarketCardApplet.java) | Java Card 3.2 – chạy trên Oracle Java Card Simulator 26.1, CLA `B0` |
| Phần mềm máy trạm (quầy thu ngân) | [host/src/marketcard/app/](host/src/marketcard/app/) | Java Swing + `javax.smartcardio` + SQLite |
| Backend đăng ký thẻ cho người dùng | [ApiServer.java](host/src/marketcard/app/ApiServer.java) | REST API + trang web (`com.sun.net.httpserver` có sẵn trong JDK) |

---

## 1. Bài toán

Siêu thị phát hành cho khách hàng một thẻ thông minh dùng để **nạp tiền** và **thanh toán** tại quầy.

- Thẻ lưu thông tin chủ thẻ (mã KH, họ tên, ngày sinh, SĐT, địa chỉ, ảnh) dưới dạng **mã hóa AES**.
- Chỉ chính chủ (biết **mã PIN**) mới dùng được thẻ; chính chủ có thể **đổi PIN**.
- Khi phát hành, **mã PIN ban đầu được sinh ngẫu nhiên tự động** (6 chữ số), chỉ hiển thị một lần cho chủ thẻ.
- **Mỗi lần thanh toán đều phải nhập PIN**; thẻ **tự trừ tiền** trong số dư.
- **Không đủ tiền → thẻ từ chối giao dịch**, phần mềm **gửi thông báo** cho chủ thẻ.
- Nhập **sai PIN 3 lần → thẻ bị khóa**, thẻ **không tự mở**: chỉ **quản trị viên (admin)** mới mở khóa được.
- Chủ thẻ **quên PIN** → admin **đặt lại PIN** (cấp PIN mới sinh ngẫu nhiên) mà **không mất dữ liệu** trên thẻ.
- Phần mềm **phân quyền tự động** theo tài khoản đăng nhập: **Quản trị viên** (admin) và **Nhân viên** (user).
- Thẻ có **cặp khóa RSA** riêng: dùng để xác thực thẻ thật/giả và ký biên lai mỗi giao dịch.
- **Người dùng tự đăng ký tạo thẻ** qua backend (web / REST API): gửi thông tin + ảnh, nhận **mã yêu cầu**, tra cứu trạng thái; admin phát hành thẻ tại quầy từ yêu cầu đó (mục 9).

## 2. Đáp ứng yêu cầu

| Yêu cầu | Cách thực hiện |
|---|---|
| Xác minh chính chủ bằng PIN, đổi được PIN | Lệnh `VERIFY_PIN (20)`, `CHANGE_PIN (21)`. PIN **không lưu dạng rõ**: thẻ lưu `SHA-1(salt ‖ PIN)`, salt ngẫu nhiên đổi mỗi lần đổi PIN. Đổi PIN phải nhập đúng PIN cũ. |
| PIN ban đầu sinh tự động | Khi bấm **Khởi tạo / Phát hành thẻ**, máy trạm sinh PIN 6 chữ số bằng `SecureRandom` (loại bỏ PIN dễ đoán như `000000`, `123456`, `987654`) rồi gửi vào lệnh `INIT (10)`. PIN chỉ hiển thị **một lần** trong hộp thoại (phải tick xác nhận đã ghi lại mới đóng được); máy trạm không lưu PIN vào CSDL, thông báo hay nhật ký APDU. Chủ thẻ đổi sang PIN riêng bằng `CHANGE_PIN (21)`. |
| Mỗi lần thanh toán đều cần PIN | Lệnh `PAY (41)` **bắt buộc** chứa PIN trong dữ liệu; thẻ kiểm tra PIN ngay trong lệnh, không phụ thuộc phiên đăng nhập trước. Nạp tiền `TOPUP (42)` cũng vậy. |
| Tự động trừ tiền | Thẻ tự tính `số dư mới = số dư − số tiền` (số học 32 bit) và ghi trong `JCSystem.beginTransaction/commitTransaction` (TH3) → không bao giờ trừ "nửa chừng". |
| Không đủ tiền → từ chối + thông báo | Thẻ trả `SW = 6A90`, số dư giữ nguyên. Phần mềm ghi giao dịch `DECLINED_FUNDS`, hiện hộp thoại + thông báo hệ thống (khay Windows) + lưu vào bảng `notifications` với số dư hiện tại và số tiền còn thiếu. |
| Khóa thẻ khi sai 3 lần – chỉ admin mở | Bộ đếm `triesLeft` (giảm **trước** khi so sánh để chống rút thẻ). Về 0 → `locked = true`. Mọi lệnh có PIN trả `6983`, **kể cả PIN đúng**, và khóa **không tự hết hạn**. Chỉ admin mở được bằng chữ ký RSA (mục 4.4). |
| Admin đặt lại PIN khi chủ thẻ quên | Khi phát hành, thẻ **ký gửi** khóa dữ liệu DEK cho admin (mã hóa bằng khóa công khai admin). Quên PIN: admin giải mã DEK, gửi PIN mới + DEK cho thẻ dưới dạng **mã hóa bằng khóa công khai của thẻ**, kèm **chữ ký admin**. Thẻ bọc lại DEK bằng PIN mới ⇒ thông tin, ảnh, số dư **giữ nguyên** (mục 4.5). |
| Phân quyền admin / user | Đăng nhập phần mềm bằng tài khoản; vai trò lấy **tự động** từ bảng `users`. **Nhân viên**: Tài khoản chủ thẻ, Thanh toán, Nạp tiền, Lịch sử. **Quản trị viên**: thêm tab **Phát hành thẻ** và **Quản trị** (mở khóa thẻ, quản lý tài khoản, nhật ký). Quyền được kiểm tra cả ở giao diện lẫn trong lớp `Accounts`; và quan trọng nhất là **thẻ tự kiểm tra chữ ký admin**, nên tài khoản user không thể mở khóa thẻ dù sửa phần mềm hay đọc trộm file CSDL. |
| (Yêu cầu chung) Mã hóa thông tin bằng AES, khóa từ PIN | Thông tin + ảnh mã hóa **AES-128-CBC** bằng khóa dữ liệu **DEK** ngẫu nhiên. DEK được "bọc" bằng **KEK = SHA-1(kekSalt ‖ PIN)[0..15]** ⇒ khóa AES sinh từ PIN. DEK chỉ nằm trong RAM (`TYPE_AES_TRANSIENT_DESELECT`) sau khi nhập đúng PIN. Đổi PIN chỉ cần bọc lại DEK. |
| (Yêu cầu chung) RSA | Thẻ tự sinh **RSA-1024** khi phát hành (`KeyPair.genKeyPair`, TH6). Khóa công khai lưu vào CSDL. Khi kết nối: xác thực thẻ bằng **challenge–response**. Mỗi giao dịch thẻ **ký biên lai** (`ALG_RSA_SHA_PKCS1`), máy trạm kiểm tra chữ ký. |
| Người dùng tự tạo thẻ qua backend | `server.bat` chạy REST API + trang web: người dùng gửi thông tin + ảnh → bảng `card_requests` (`PENDING`), nhận **mã yêu cầu** để tra cứu. Admin nạp yêu cầu vào form ở tab **Phát hành thẻ** rồi phát hành lên thẻ trắng → `ISSUED` kèm mã thẻ, hoặc **từ chối** kèm lý do. Backend không ghi thẻ, không sinh PIN nên bảo mật của thẻ giữ nguyên (mục 9). |
| (Yêu cầu chung) Có CSDL, giao diện, demo | SQLite `host/data/marketcard.db`: khách hàng, sản phẩm, giao dịch, chi tiết hóa đơn, thông báo, tài khoản, nhật ký quản trị. Giao diện Swing: màn hình đăng nhập, 4–6 tab tùy vai trò + nhật ký APDU. |

## 3. Cấu trúc thư mục

```
Marketcard/
├── README.md
├── applet/
│   ├── src/marketcard/MarketCardApplet.java   ← applet Java Card
│   ├── .project, .classpath, .settings/       ← project Eclipse (mục 6.7)
│   └── *.launch                               ← lệnh External Tools trong Eclipse: khởi động thẻ ảo / nạp lại applet
├── javacard/                                  ← các file .bat chạy thẻ ảo Oracle Java Card Simulator (mục 6.3)
│   ├── 1-cai-dat-mot-lan.bat … 5-dung-the-ao.bat, chay-tat-ca.bat
│   ├── env.bat                                ← đường dẫn JDK / Java Card Kit
│   ├── marketcard.conf                        ← cấu hình converter (AID package / applet)
│   ├── scp-keys.properties                    ← khóa SCP03 của simulator
│   └── client/src/…/DeployMarketCard.java     ← tự nạp (load + install) applet vào simulator
└── host/
    ├── build.bat / run.bat                    ← biên dịch / chạy phần mềm
    ├── server.bat                             ← chạy backend đăng ký thẻ (mục 9)
    ├── lib/                                   ← đặt sqlite-jdbc-*.jar vào đây
    ├── data/marketcard.db                     ← CSDL (tự tạo khi chạy lần đầu)
    └── src/marketcard/app/
        ├── App.java              điểm khởi chạy: đăng nhập → cửa sổ chính
        ├── LoginDialog.java      màn hình đăng nhập, đổi mật khẩu
        ├── Accounts.java         tài khoản, phân quyền admin/user, khóa RSA admin, nhật ký quản trị
        ├── MainFrame.java        giao diện chính (GUI.java trong Connect.pdf)
        ├── SmartCardWork.java    các hàm giao tiếp thẻ – mỗi hàm = 1 lệnh APDU
        ├── PcscTransport.java    kết nối PC/SC: terminal.connect("T=0") (Connect.pdf)
        ├── CardTransport.java    interface kênh APDU
        ├── Database.java         CSDL SQLite
        ├── CardInfo.java, CardStatus.java, TxReceipt.java   mô hình dữ liệu
        ├── CardOpException.java  mã lỗi SW → thông báo tiếng Việt
        ├── PinGenerator.java     sinh PIN ban đầu ngẫu nhiên (SecureRandom)
        ├── PinDialog.java, Ui.java, Hex.java                giao diện / tiện ích
        ├── ServerMain.java       điểm khởi chạy backend (không mở giao diện)
        ├── ApiServer.java        REST API: tạo / tra cứu yêu cầu tạo thẻ
        ├── CardRequests.java     bảng card_requests: kiểm tra dữ liệu, mã yêu cầu, trạng thái
        ├── WebPage.java          trang web đăng ký + tra cứu (phục vụ tại "/")
        ├── Json.java             đọc/ghi JSON tối giản (không cần thư viện ngoài)
```

## 4. Thiết kế applet

### 4.1 AID & CLA

| | Giá trị |
|---|---|
| Package AID | `11 22 33 44 55 00` |
| Applet AID | `11 22 33 44 55 00 00` |
| CLA | `B0` (theo Connect.pdf) |

> Nếu đổi AID trong `javacard/marketcard.conf` thì sửa hằng `APPLET_AID` trong `SmartCardWork.java` cho khớp.

### 4.2 Bảng lệnh APDU

| INS | Lệnh | Cần | Dữ liệu gửi | Dữ liệu trả về |
|---|---|---|---|---|
| `14` | SET_ADMIN_KEY – nạp khóa công khai admin | **thẻ trắng** | `modulus(128) ‖ exponent` | – |
| `10` | INIT – phát hành thẻ | thẻ trắng, đã nạp khóa admin | `pinLen ‖ PIN ‖ infoLen ‖ info` | `cardId` (8 byte) |
| `12` | GET_PUBKEY | đã phát hành | – | `modLen(2) ‖ modulus ‖ expLen(2) ‖ exponent` |
| `13` | GET_STATUS | – | – | `state ‖ cardId(8) ‖ triesLeft ‖ locked ‖ 0000 0000 ‖ lastSeen(4) ‖ maxTries ‖ 0000 ‖ adminKey` |
| `20` | VERIFY_PIN | – | `time(4) ‖ pinLen ‖ PIN` | – |
| `21` | CHANGE_PIN | PIN cũ | `time(4) ‖ oldLen ‖ old ‖ newLen ‖ new` | – |
| `22` | LOGOUT | – | – | – |
| `30` | GET_INFO | phiên PIN | – | thông tin (đã giải mã) |
| `31` | UPDATE_INFO | phiên PIN | thông tin mới (≤ 224 byte) | – |
| `32` | SET_PHOTO | phiên PIN | P1P2 = offset, ≤ 128 byte | – |
| `33` | GET_PHOTO | phiên PIN | P1P2 = offset | ≤ 128 byte ảnh |
| `34` / `35` | SET / GET_PHOTO_LEN | phiên PIN | độ dài (2) | độ dài (2) |
| `40` | GET_BALANCE | phiên PIN | – | `balance(4) ‖ txCounter(2)` |
| `41` | PAY | **PIN trong lệnh** | `time(4) ‖ pinLen ‖ PIN ‖ amount(4) ‖ nonce(8)` | `newBalance(4) ‖ txCounter(2) ‖ chữ ký RSA(128)` |
| `42` | TOPUP | **PIN trong lệnh** | như PAY | như PAY |
| `50` | AUTH – xác thực thẻ | đã phát hành | challenge (8–64 byte) | chữ ký RSA trên `'A' ‖ cardId ‖ challenge` |
| `60` | ADMIN_CHALLENGE | đã phát hành | – | `nonce` ngẫu nhiên 16 byte (dùng 1 lần) |
| `61` | ADMIN_UNLOCK – admin mở khóa | vừa xin nonce | chữ ký admin (128 byte) trên `'U' ‖ cardId ‖ nonce` | – |
| `62` | GET_ESCROW – DEK ký gửi | đã phát hành | – | `RSA_ENC(khóa công khai admin, DEK)` (128 byte) |
| `63` P1=`00` | ADMIN_RESET_PIN – bước 1 | đã phát hành | `RSA_ENC(khóa công khai thẻ, pinLen ‖ PIN mới ‖ DEK)` (128 byte) | – |
| `63` P1=`01` | ADMIN_RESET_PIN – bước 2 | vừa xin nonce + bước 1 | chữ ký admin trên `'R' ‖ cardId ‖ nonce ‖ khối bước 1` | – |

Chữ ký biên lai được tính trên: `'P'/'T' ‖ cardId ‖ amount ‖ newBalance ‖ txCounter ‖ nonce ‖ time`.
`nonce` ngẫu nhiên do máy trạm tạo ⇒ không thể dùng lại (replay) biên lai cũ.

### 4.3 Status word

| SW | Ý nghĩa |
|---|---|
| `9000` | Thành công |
| `63Cx` | Sai PIN, còn `x` lần thử |
| `6983` | Thẻ đang bị khóa (chờ admin mở) |
| `6A90` | **Số dư không đủ** – giao dịch bị từ chối |
| `6A91` | Nạp tiền vượt giới hạn số dư (32 bit) |
| `6A92` / `6A93` | Thẻ chưa phát hành / đã phát hành |
| `6A94` | PIN không đúng định dạng (4–8 chữ số) |
| `6982` | Chưa xác thực PIN |
| `6985` | `ADMIN_UNLOCK` khi chưa xin nonce (hoặc gửi lại chữ ký cũ) |
| `6A95` | Chữ ký mở khóa của admin không hợp lệ |
| `6A96` | Chưa nạp khóa admin nên không phát hành được |
| `6A80` | Đặt lại PIN: DEK gửi lên không khớp giá trị kiểm tra trên thẻ |

### 4.4 Khóa thẻ và mở khóa bởi admin

1. Sai PIN 3 lần → `locked = true`. Thẻ **không tự mở** theo thời gian (thẻ không có đồng hồ tin cậy).
   Trong lúc khóa, mọi lệnh có PIN trả `6983` kể cả PIN đúng; số dư và dữ liệu giữ nguyên.
2. **Khi phát hành**, phần mềm nạp **khóa công khai RSA-1024 của admin** vào thẻ (`SET_ADMIN_KEY`) rồi mới `INIT`.
   Lệnh `SET_ADMIN_KEY` chỉ chạy được khi thẻ còn trắng ⇒ thẻ đã phát hành thì không ai thay được khóa admin.
3. **Mở khóa** (RSA challenge–response):
   - phần mềm xin `nonce` (`ADMIN_CHALLENGE`);
   - ký `'U' ‖ cardId ‖ nonce` bằng **khóa bí mật admin**;
   - gửi chữ ký (`ADMIN_UNLOCK`). Thẻ kiểm tra bằng khóa công khai admin. Đúng thì `locked = false`, `triesLeft = 3`; **mã PIN giữ nguyên**.
4. `nonce` nằm trong RAM và **chỉ dùng một lần**: gửi lại chữ ký cũ (tấn công phát lại) bị từ chối `6985`.
5. Khóa bí mật admin **không bao giờ lưu dạng rõ**. Trong CSDL nó được mã hóa **AES-256-GCM** bằng khóa sinh từ mật khẩu admin (PBKDF2), và chỉ được giải mã vào RAM khi admin đăng nhập. Tài khoản nhân viên không có khóa này.

Trường `time` (4 byte) trong các lệnh có PIN vẫn được giữ: thẻ dùng nó trong biên lai ký RSA.

### 4.5 Admin đặt lại PIN khi chủ thẻ quên PIN

Dữ liệu trên thẻ được mã hóa bằng DEK, còn DEK được bọc bằng khóa sinh từ PIN. Nếu chỉ "đổi PIN" mà không có DEK thì toàn bộ thông tin và ảnh sẽ mất. Vì vậy:

1. **Khi phát hành**, thẻ tính:
   - `dekEscrow = RSA_ENC(khóa công khai admin, DEK)`;
   - `dekCheck = SHA-1(DEK)[0..7]`.

   Chỉ người có **khóa bí mật admin** mới giải mã được `dekEscrow`.
2. **Khi chủ thẻ quên PIN**, admin kiểm tra giấy tờ rồi bấm **Đặt lại PIN** (tab Quản trị). Phần mềm:
   1. đọc `dekEscrow` (`GET_ESCROW`) và giải mã DEK bằng khóa bí mật admin;
   2. sinh **PIN mới ngẫu nhiên** (như lúc phát hành);
   3. mã hóa `pinLen ‖ PIN mới ‖ DEK` bằng **khóa công khai của thẻ** (lấy trong CSDL). PIN mới và DEK **không bao giờ đi trên đường truyền dạng rõ**;
   4. xin `nonce` rồi ký `'R' ‖ cardId ‖ nonce ‖ khối mã hóa` bằng khóa bí mật admin;
   5. gửi khối mã hóa (`63` P1=`00`) rồi gửi chữ ký (`63` P1=`01`).
3. **Thẻ**:
   - kiểm tra chữ ký admin (nonce dùng 1 lần);
   - giải mã khối bằng **khóa bí mật của thẻ**;
   - so `SHA-1(DEK)` với `dekCheck`;
   - **bọc lại DEK bằng PIN mới**;
   - mở khóa và đặt lại 3 lần nhập PIN. Tất cả trong một giao dịch.
4. PIN mới chỉ hiện **một lần** cho chủ thẻ; nhật ký quản trị ghi `RESET_PIN` nhưng **không ghi PIN**. Chủ thẻ nên đổi sang PIN riêng.

| Tình huống | Thao tác admin | PIN | Dữ liệu |
|---|---|---|---|
| Nhập sai nhưng còn nhớ PIN | **Mở khóa thẻ** | giữ nguyên | giữ nguyên |
| Quên PIN | **Đặt lại PIN** | PIN mới sinh ngẫu nhiên | giữ nguyên |

### 4.6 Kiến thức từ các bài thực hành đã áp dụng

| Bài | Áp dụng trong project |
|---|---|
| TH1 – APDU | `setIncomingAndReceive` + vòng `receiveBytes` (hàm `receiveAll`, hỗ trợ bộ đệm 133 byte), `setOutgoing/setOutgoingLength/sendBytesLong` (gửi phản hồi từ nhiều vùng nhớ trong `PAY`) |
| TH2 – Đối tượng tạm thời | `makeTransientByteArray/BooleanArray(CLEAR_ON_DESELECT)` cho bộ đệm, cờ phiên PIN; khóa AES transient |
| TH3 – Giao dịch | `beginTransaction/commitTransaction` khi trừ/cộng tiền, đổi PIN, ghi thông tin |
| TH4 – install | Cấp phát toàn bộ đối tượng trong constructor, `register(bArray, bOffset+1, bArray[bOffset])` |
| TH6 – Mật mã | `MessageDigest.ALG_SHA`, `Cipher.ALG_AES_BLOCK_128_ECB/CBC_NOPAD`, `KeyPair.ALG_RSA` 1024, `Signature.ALG_RSA_SHA_PKCS1` (ký biên lai + **kiểm tra chữ ký admin** với `KeyBuilder.TYPE_RSA_PUBLIC`), `Cipher.ALG_RSA_PKCS1` (ký gửi DEK cho admin, giải mã PIN mới khi đặt lại PIN), `RandomData` |
| Connect.pdf | `TerminalFactory → terminal.connect("T=0") → SELECT AID`, CLA `B0`, tách `SmartCardWork` / giao diện |

## 5. CSDL (SQLite)

| Bảng | Nội dung |
|---|---|
| `customers` | `card_id`, mã KH, họ tên, SĐT, **khóa công khai RSA** của thẻ, ngày phát hành |
| `products` | danh mục hàng (tự thêm 12 sản phẩm mẫu lần đầu chạy) |
| `transactions` | mỗi lần nạp/thanh toán: số tiền, số dư sau, số GD trên thẻ, trạng thái (`SUCCESS`, `DECLINED_FUNDS`, `FAILED_PIN`), chữ ký RSA, kết quả kiểm tra chữ ký |
| `transaction_items` | chi tiết hóa đơn (sản phẩm, SL, đơn giá) |
| `notifications` | thông báo gửi tới chủ thẻ (thanh toán, từ chối, sai PIN, khóa thẻ, mở khóa, đổi PIN…) |
| `users` | tài khoản phần mềm: tên đăng nhập, họ tên, **vai trò** (`ADMIN`/`USER`), mật khẩu băm **PBKDF2-HMAC-SHA256** có salt; với admin thêm khóa bí mật RSA đã mã hóa AES-256-GCM |
| `admin_key` | khóa công khai RSA-1024 của admin (nạp vào thẻ khi phát hành) |
| `audit_log` | nhật ký quản trị: đăng nhập/đăng xuất, phát hành thẻ, **mở khóa thẻ**, **đặt lại PIN** (không ghi PIN), tạo/xóa tài khoản, đổi mật khẩu, hoàn tất / từ chối yêu cầu online |
| `card_requests` | yêu cầu tạo thẻ người dùng gửi qua backend: mã yêu cầu, mã KH, họ tên, ngày sinh, SĐT, địa chỉ, ảnh, trạng thái (`PENDING` / `ISSUED` / `REJECTED`), mã thẻ đã phát hành, lý do từ chối, admin xử lý |

Thông tin cá nhân đầy đủ chỉ nằm **trên thẻ** (đã mã hóa); CSDL chỉ giữ thông tin tối thiểu để tra cứu.

### 5.1 Tài khoản và phân quyền

Lần chạy đầu, phần mềm tự sinh cặp khóa admin và tạo 2 tài khoản mặc định:

| Tên đăng nhập | Mật khẩu mặc định | Vai trò |
|---|---|---|
| `admin` | `admin123` | Quản trị viên |
| `nhanvien` | `nhanvien123` | Nhân viên |

Lần đăng nhập đầu tiên phần mềm **bắt buộc đổi mật khẩu**. Admin tạo thêm tài khoản ở tab **Quản trị**; tài khoản mới cũng phải đổi mật khẩu khi đăng nhập lần đầu. Sai mật khẩu 5 lần liên tiếp thì màn hình đăng nhập tạm khóa 30 giây.

| Chức năng | Nhân viên | Quản trị viên |
|---|:---:|:---:|
| Tài khoản chủ thẻ, Thanh toán, Nạp tiền, Lịch sử | ✓ | ✓ |
| Phát hành thẻ | – | ✓ |
| Xem / nạp / từ chối yêu cầu tạo thẻ gửi qua web | – | ✓ |
| Mở khóa thẻ bị khóa do sai PIN | – | ✓ |
| Đặt lại PIN khi chủ thẻ quên PIN | – | ✓ |
| Thêm / xóa tài khoản, xem nhật ký quản trị | – | ✓ |
| Đổi mật khẩu của mình | ✓ | ✓ |

Người dùng (khách hàng) **không cần tài khoản** để gửi yêu cầu tạo thẻ qua backend; tra cứu phải có đúng mã yêu cầu + số điện thoại.

> ⚠️ Khóa bí mật admin chỉ nằm trong `host/data/marketcard.db`. **Mất file này = không mở khóa được các thẻ đã phát hành.** Hãy sao lưu file CSDL.

## 6. Hướng dẫn chạy

Thẻ ảo chạy bằng **Oracle Java Card Development Kit 26.1** (Simulator + Tools). Phần mềm máy trạm kết nối với thẻ ảo qua
PC/SC, thông qua đầu đọc **`Oracle Java Card PCSC Reader 0`** do driver của Oracle tạo ra (giống như cắm một đầu đọc thẻ thật).
Mọi thao tác đã được gói trong các file `.bat`, chỉ cần **nhấp đúp** để chạy.

### 6.1 Yêu cầu

| Thành phần | Vị trí mặc định | Ghi chú |
|---|---|---|
| JDK 25 | `C:\Program Files\Java\jdk-25.0.5.1` | Phần mềm máy trạm chạy được với JDK 17 trở lên |
| Java Card Development Kit **Simulator** 26.1 (Windows) | `C:\JavaCard\simulator` | Giải nén file `java_card_devkit_simulator-win-bin-v26.1-….zip` |
| Java Card Development Kit **Tools** 26.1 | `C:\JavaCard\tools` | Giải nén file `java_card_devkit_tools-bin-v26.1-….zip` |
| Thư viện SQLite JDBC | `host\lib\` | Xem mục 6.2 |
| NetBeans *(tuỳ chọn)* | | Mở project phần mềm máy trạm (`host`) |
| Eclipse *(tuỳ chọn)* | | Sửa code applet (`applet`) |

Hai bộ Simulator và Tools tải ở trang **Java Card Downloads** của Oracle. Nếu cài JDK hoặc Java Card Kit ở thư mục khác, sửa
đường dẫn trong `javacard\env.bat` (mục 6.3).

### 6.2 Tải thư viện SQLite

Tải 2 file từ Maven Central và đặt vào `host/lib/`:

- `sqlite-jdbc-3.44.1.0.jar` – `https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/3.44.1.0/`
- `slf4j-api-1.7.36.jar` (thư viện log mà sqlite-jdbc bắt buộc phải có) – `https://repo1.maven.org/maven2/org/slf4j/slf4j-api/1.7.36/`

> Khi chạy có thể thấy cảnh báo `SLF4J: Failed to load class "org.slf4j.impl.StaticLoggerBinder"` – vô hại, bỏ qua.

### 6.3 Các file .bat

**Thư mục `javacard\` – thẻ ảo**

| File | Khi nào chạy | Việc làm |
|---|---|---|
| `1-cai-dat-mot-lan.bat` | **Một lần** trên mỗi máy | Cài đặt thẻ ảo (cần quyền Admin) – mục 6.4 |
| `3-khoi-dong-the-ao.bat` | **Mỗi lần demo** | Bật thẻ ảo và nạp applet – mục 6.5 |
| `2-build-cap.bat` | Khi cần file CAP | Biên dịch applet → `marketcard.cap` – mục 6.7 |
| `4-nap-lai-applet.bat` | Sau khi **sửa code applet** | Build lại và nạp applet mới (thẻ ảo về trạng thái trắng) – mục 6.7 |
| `5-dung-the-ao.bat` | Khi kết thúc | Tắt thẻ ảo |
| `chay-tat-ca.bat` | Demo không cần NetBeans | Bật thẻ ảo + mở luôn phần mềm máy trạm |
| `env.bat` | *Không chạy trực tiếp* | Khai báo đường dẫn JDK / Java Card Kit, các script khác tự gọi |

**Thư mục `host\` – phần mềm máy trạm và backend**

| File | Việc làm |
|---|---|
| `build.bat` | Biên dịch mã nguồn `host\src` vào `host\out` |
| `run.bat` | Chạy phần mềm máy trạm (tự biên dịch nếu chưa có `out`) |
| `server.bat` | Chạy backend đăng ký thẻ, mặc định cổng 8080 (mục 9) |

Chi tiết từng file:

- **`env.bat`** – chứa đường dẫn `JAVA_HOME`, `JC_HOME_SIMULATOR`, `JC_HOME_TOOLS`, cổng simulator (`9025`) và tên đầu đọc.
  Nếu biến môi trường hệ thống đã trỏ đúng thì dùng biến đó, không thì dùng giá trị mặc định ở bảng mục 6.1.
  Sai đường dẫn thì các script báo `[LOI] Khong tim thay ...` – sửa lại 3 dòng `set` đầu file.
- **`1-cai-dat-mot-lan.bat`** – tự xin quyền Administrator, rồi chạy 4 bước `[1/4]`…`[4/4]`:
  đặt biến môi trường, nạp khóa SCP03 vào simulator (`Configurator.jar`), cài driver PC/SC, build CAP.
  Chạy lại nhiều lần không sao (đầu đọc đã có thì bỏ qua). Nếu simulator đang chạy, script tắt nó trước khi cấu hình.
- **`2-build-cap.bat`** – `javac` biên dịch `applet\src\marketcard\MarketCardApplet.java` với thư viện Java Card API 3.2,
  `converter` chuyển thành `javacard\deliverables\marketcard\javacard\marketcard.cap` (kèm `.exp`, `.jca`) theo cấu hình
  `javacard\marketcard.conf`, rồi biên dịch chương trình nạp applet (`javacard\client`).
- **`3-khoi-dong-the-ao.bat`** – nếu chưa có file CAP thì tự build. Mở cửa sổ **Oracle Java Card Simulator** (cổng 9025),
  chờ tối đa 30 giây, rồi nạp applet:
  - thẻ ảo **chưa có** applet → Load + Install, kiểm tra `SELECT` trả `9000`;
  - thẻ ảo **đã có** applet (simulator vẫn đang chạy từ trước) → giữ nguyên, không mất dữ liệu thẻ.

  Báo **`THE AO SAN SANG`** là xong. Thêm tham số `-reinstall` (chạy từ dòng lệnh) để gỡ applet cũ và nạp lại.
- **`4-nap-lai-applet.bat`** – gọi `2-build-cap.bat` rồi `3-khoi-dong-the-ao.bat -reinstall`. Thẻ ảo trở về **thẻ trắng**,
  khách hàng cũ vẫn còn trong CSDL – chỉ cần phát hành thẻ mới.
- **`5-dung-the-ao.bat`** – tắt simulator (`jcsw.exe`). Toàn bộ dữ liệu trên thẻ ảo mất; lần bật sau là thẻ trắng.
- **`chay-tat-ca.bat`** – chạy `3-khoi-dong-the-ao.bat`, rồi `host\build.bat` và mở `host\run.bat` trong cửa sổ mới.
- **`host\build.bat` / `host\run.bat`** – dùng `java` / `javac` trong PATH, thư viện trong `host\lib`.
  `run.bat` chỉ tự biên dịch khi **chưa có** `out\marketcard\app\App.class`; sau khi sửa code (hoặc lấy code mới) phải chạy `build.bat`.
- **`host\server.bat`** – tham số tuỳ chọn: `--port 9000 --host 127.0.0.1 --db data/marketcard.db` (mục 9.2).

Các file khác trong `javacard\`: `marketcard.conf` (AID package `11 22 33 44 55 00`, applet `11 22 33 44 55 00 00` –
phải trùng `SmartCardWork.APPLET_AID`), `scp-keys.properties` (khóa SCP03 mẫu của Oracle, chỉ dùng cho simulator),
`client\src\…\DeployMarketCard.java` (chương trình nạp applet, dựa trên mẫu HelloWorld của Oracle).

### 6.4 Cài đặt lần đầu (một lần trên mỗi máy)

1. Giải nén Simulator và Tools vào `C:\JavaCard` (mục 6.1), tải thư viện SQLite (mục 6.2).
2. Nhấp đúp **`javacard\1-cai-dat-mot-lan.bat`** → Windows hỏi quyền Admin → **Yes**.
3. Chờ cửa sổ chạy hết 4 bước và hiện **`HOAN TAT`** → nhấn phím bất kỳ để đóng.
4. Kiểm tra (nếu muốn): **Device Manager → Smart card readers** có **Oracle Java Card PCSC Reader 0**.

Hiện `CO LOI` → đọc dòng lỗi phía trên (thường là sai đường dẫn trong `env.bat`), sửa rồi chạy lại.

### 6.5 Chạy thẻ ảo (mỗi lần demo)

1. Nhấp đúp **`javacard\3-khoi-dong-the-ao.bat`**.
2. Một cửa sổ **Oracle Java Card Simulator** mở ra – **giữ cửa sổ này mở** suốt lúc demo (đóng nó = rút thẻ).
3. Cửa sổ script hiện **`THE AO SAN SANG`** → nhấn phím bất kỳ để đóng cửa sổ script.
4. Kết thúc: chạy **`javacard\5-dung-the-ao.bat`** (hoặc đóng cửa sổ simulator).

### 6.6 Chạy phần mềm máy trạm

Thẻ ảo phải đang chạy (mục 6.5) trước khi bấm **Kết nối**.

**Cách 1 – một cú nhấp:** nhấp đúp `javacard\chay-tat-ca.bat` (bật thẻ ảo, biên dịch và mở phần mềm).

**Cách 2 – dòng lệnh** (trong thư mục `host`):

```powershell
cd F:\Marketcard\host
.\build.bat
.\run.bat
```

**Cách 3 – NetBeans.**

> **Lưu ý – lấy code từ GitHub về thì KHÔNG tạo project mới.**
> Thư mục `host` đã có sẵn project NetBeans (`build.xml`, `nbproject/`). Nếu chọn *New Project* với
> thư mục này, NetBeans báo lỗi:
> *"Cannot place the project in a project folder that already contains NetBeans project."*
> Cách làm đúng là **mở** project có sẵn:
>
> 1. **File → Open Project** (Ctrl + Shift + O) → chọn thư mục `...\Marketcard\host`
>    (có biểu tượng cốc cà phê) → **Open Project**. Thư viện, main class và encoding đã được cấu hình sẵn.
> 2. Nếu project hiện chữ đỏ hoặc có thông báo *Resolve Project Problems* (thường do máy dùng JDK cũ hơn
>    JDK lúc tạo project): chuột phải project → **Properties** → **Libraries** chọn *Java Platform* đang có trên máy,
>    **Sources** đặt *Source/Binary Format* ≤ phiên bản JDK đó (vd `17`).
> 3. (Nên làm) **Properties → Run** → *Working Directory* = thư mục `host` trên máy đó (thiết lập này lưu
>    trong `nbproject/private/` nên không đi theo GitHub).
> 4. Chạy `javacard\3-khoi-dong-the-ao.bat` rồi bấm **Run Project (F6)**.
>
> Chỉ làm các bước tạo mới bên dưới khi thư mục `host` **chưa có** `nbproject/` (vd tự chép mã nguồn sang
> không kèm cấu hình NetBeans).

Tạo project mới (bản NetBeans mới, mục nằm trong nhóm **Java with Ant**):

1. **File → New Project** → ở *Categories* bấm mũi tên mở **Java with Ant** → chọn
   **Java Project with Existing Sources** → **Next** (lần đầu NetBeans có thể kích hoạt tính năng Java SE, chờ xong).
2. *Project Name*: `MarketCard`; *Project Folder*: `F:\Marketcard\host` → **Next**.
3. *Source Package Folders* → **Add Folder…** → chọn `F:\Marketcard\host\src` → **Finish**.
   Không thêm thư mục `applet` (applet dùng API Java Card, được build bằng `javacard\2-build-cap.bat`).
4. Chuột phải project → **Properties**:
   - **Sources**: *Encoding* = `UTF-8`, *Source/Binary Format* = `17` (hoặc ≥ 11).
   - **Libraries** → *Classpath* **+** → **Add JAR/Folder** → chọn 2 file jar trong `host\lib`.
   - **Run**: *Main Class* = `marketcard.app.App`; *Working Directory* = `F:\Marketcard\host`.
5. Chạy `javacard\3-khoi-dong-the-ao.bat` rồi bấm **Run Project (F6)**.

### 6.7 Sửa applet (Eclipse)

1. Eclipse → **File → Import → General → Existing Projects into Workspace** → *Select root directory* = `F:\Marketcard\applet`
   → **Finish**. Project `MarketCardApplet` đã khai báo sẵn thư viện Java Card API 3.2
   (`C:\JavaCard\tools\lib\api_classic-3.2.0.jar`), lỗi được báo ngay khi gõ.
2. Sửa code → lưu.
3. Đưa bản mới lên thẻ ảo: nhấp đúp **`javacard\4-nap-lai-applet.bat`**, hoặc trong Eclipse chọn
   **Run → External Tools → MarketCard - Build va nap lai applet**.
   Chỉ cần file CAP (vd để nộp bài): chạy `javacard\2-build-cap.bat`.
4. Trong phần mềm máy trạm bấm **Ngắt kết nối** → **Kết nối** lại → thẻ trắng → phát hành thẻ mới.

Lệnh **Run → External Tools → MarketCard - Khoi dong the ao** tương đương nhấp đúp `3-khoi-dong-the-ao.bat`.

### 6.8 Kịch bản demo

0. Chạy thẻ ảo (mục 6.5), mở phần mềm (mục 6.6) → màn hình **Đăng nhập**: đăng nhập `admin` / `admin123` → đổi mật khẩu theo yêu cầu.
   Thanh trạng thái hiện **Quản trị viên: admin**, có đủ 6 tab.
1. Ô **Đầu đọc** ở góc trên đã chọn sẵn `Oracle Java Card PCSC Reader 0` → **Kết nối** (thanh trạng thái hiện *Thẻ trắng*).
2. Tab **Phát hành thẻ** (chỉ admin): nhập thông tin, chọn ảnh → **Khởi tạo / Phát hành thẻ**.
   Phần mềm tự nạp khóa công khai admin vào thẻ trước khi phát hành.
   Hệ thống tự sinh **mã PIN 6 số** và hiện một lần duy nhất → ghi lại, tick *Chủ thẻ đã ghi nhớ / ghi lại mã PIN* → OK.
   Thẻ sinh RSA, khóa công khai lưu CSDL, thanh trạng thái hiện **RSA: Thẻ hợp lệ**.
3. Tab **Tài khoản chủ thẻ** → **Đăng nhập bằng PIN** → thông tin được giải mã từ thẻ.
   Thử **Lưu thông tin**, **Đổi ảnh**, **Đổi mã PIN** (nhập PIN được cấp → PIN mới tự chọn).
4. Tab **Nạp tiền**: nạp 200.000 đ → nhập PIN → biên lai có chữ ký RSA hợp lệ.
5. Tab **Thanh toán**: thêm hàng vào giỏ → **Thanh toán bằng thẻ** → nhập PIN → thẻ tự trừ tiền, in biên lai.
6. Thanh toán một giỏ hàng lớn hơn số dư → thẻ trả `6A90`, giao dịch **bị từ chối**, hiện thông báo
   (số dư hiện tại, số tiền còn thiếu) – xem lại ở tab **Lịch sử & Thông báo**.
7. **Đăng xuất phần mềm** → đăng nhập `nhanvien` / `nhanvien123` (đổi mật khẩu): chỉ còn 4 tab,
   không có Phát hành thẻ và Quản trị. **Kết nối** lại thẻ.
8. Nhập sai PIN 3 lần → thẻ **khóa**, thanh trạng thái hiện `THẺ BỊ KHÓA – cần quản trị viên mở khóa`;
   nhập PIN đúng vẫn bị từ chối, chờ bao lâu cũng không tự mở. Nhân viên không có chức năng mở khóa.
9. **Đăng xuất phần mềm** → đăng nhập `admin` → **Kết nối** → tab **Quản trị** → **Mở khóa thẻ** → xác nhận.
   Thẻ kiểm tra chữ ký admin, mở khóa, đặt lại 3 lần nhập PIN; nhật ký quản trị ghi lại thao tác.
   Chủ thẻ đăng nhập lại bằng **PIN cũ**.
10. **Quên PIN**: tab **Quản trị** → **Đặt lại PIN** → xác nhận. Hệ thống sinh **PIN mới**, hiện một lần, thẻ được mở khóa.
    Tab **Tài khoản chủ thẻ** → đăng nhập bằng PIN mới: thông tin, ảnh, số dư **vẫn còn nguyên**; PIN cũ không dùng được nữa.
11. Khung **Nhật ký APDU** ở dưới hiển thị mọi lệnh/phản hồi (dữ liệu chứa PIN được ẩn).
12. **Người dùng tự đăng ký thẻ** (mục 9): nhấp đúp `host\server.bat` → trình duyệt vào `http://localhost:8080/`.
    Điền họ tên, ngày sinh, SĐT, ảnh → **Gửi yêu cầu tạo thẻ** → nhận mã `YC…`; ô **Tra cứu** hiện *Đang chờ phát hành tại quầy*.
13. Trên phần mềm quầy (đăng nhập `admin`), tab **Phát hành thẻ** → khung **Yêu cầu tạo thẻ từ khách hàng** hiện yêu cầu vừa gửi
    (tối đa 20 giây, hoặc bấm **Làm mới**) → chọn → **Nạp vào form phát hành** → thông tin + ảnh được điền sẵn.
    Kết nối thẻ trắng → **Khởi tạo / Phát hành thẻ** → PIN hiện một lần. Tra cứu lại trên web: *Đã phát hành thẻ* + mã thẻ.
14. Gửi thêm một yêu cầu → admin chọn → **Từ chối yêu cầu** + nhập lý do → tra cứu trên web thấy *Bị từ chối* và lý do.
    Tab **Quản trị → Nhật ký** ghi *Hoàn tất yêu cầu online* / *Từ chối yêu cầu online*.

> Tắt / khởi động lại thẻ ảo sẽ tạo lại thẻ trắng (khách hàng cũ trong CSDL vẫn còn, cứ phát hành thẻ mới).
> Muốn đưa thẻ ảo về trắng mà không tắt simulator: chạy `javacard\4-nap-lai-applet.bat`.
> Muốn xóa sạch dữ liệu máy trạm: xóa `host/data/marketcard.db`.

### 6.9 Xử lý lỗi thường gặp

**Thẻ ảo / kết nối**

| Hiện tượng | Cách xử lý |
|---|---|
| Ô **Đầu đọc** không có `Oracle Java Card PCSC Reader 0` | Driver chưa cài → chạy lại `1-cai-dat-mot-lan.bat` (chọn **Yes** ở hộp thoại Admin) rồi bấm **Làm mới**. Kiểm tra **Device Manager → Smart card readers**. |
| Bấm **Kết nối** báo không kết nối được thẻ | Thẻ ảo chưa chạy hoặc cửa sổ simulator đã bị đóng → chạy `3-khoi-dong-the-ao.bat`, chờ `THE AO SAN SANG`, rồi **Kết nối** lại. |
| Kết nối báo không có applet (`6A82`) | Simulator vừa khởi động lại mà chưa nạp applet → chạy `3-khoi-dong-the-ao.bat`. |
| Script báo `Khong ket noi duoc simulator` / `Simulator khong mo cong 9025` | Cổng 9025 đang bị chiếm hoặc simulator treo → chạy `5-dung-the-ao.bat` rồi `3-khoi-dong-the-ao.bat`. |
| Lỗi SCP / xác thực khi nạp applet | Khóa trong `scp-keys.properties` khác khóa đã nạp vào simulator → chạy lại `1-cai-dat-mot-lan.bat`. |
| Script báo `[LOI] Khong tim thay JDK / Java Card Simulator / Tools` | Sửa đường dẫn trong `javacard\env.bat`. |
| `2-build-cap.bat` báo lỗi biên dịch | Lỗi trong code applet – đọc dòng lỗi `javac` / `converter`, sửa trong Eclipse (mục 6.7). |
| Thẻ phát hành bằng applet cũ không mở khóa / đặt lại PIN được | Applet cũ thiếu khóa admin / DEK ký gửi → chạy `4-nap-lai-applet.bat` và phát hành thẻ mới. |

**`server.bat` báo `Address already in use` / `BindException`**

Cổng 8080 đang bị chương trình khác dùng → chạy cổng khác: `.\server.bat --port 9000`, rồi vào `http://localhost:9000/`.
Máy khác trong LAN không vào được: cho phép cổng đó trong **Windows Defender Firewall** (Inbound Rules).

**Các dòng log trong cửa sổ Output của NetBeans – không phải lỗi**

| Dòng log | Ý nghĩa |
|---|---|
| `Note: ... uses or overrides a deprecated API` | Cảnh báo biên dịch, không ảnh hưởng chạy (đã sửa trong bản mới). |
| `SLF4J: Failed to load class "org.slf4j.impl.StaticLoggerBinder"` | Thư viện log của sqlite-jdbc không có bộ ghi log → tự tắt log. Vô hại. |
| `WARNING: A restricted method in java.lang.System has been called` … `--enable-native-access` | JDK 24 trở lên cảnh báo khi sqlite-jdbc nạp thư viện native. Vô hại. Muốn tắt: **Properties → Run → VM Options** = `--enable-native-access=ALL-UNNAMED`. |

**Lấy bản code mới**: nếu tải bằng nút *Download ZIP* (thư mục `Marketcard-main`) thì phải tải lại ZIP;
nếu dùng `git clone` thì chạy `git pull` trong thư mục project. Sau đó chạy `host\build.bat` (hoặc **Clean and Build** trong NetBeans).

## 7. Kiểm thử đã thực hiện

Applet đã được chạy thử trên một bộ giả lập API Java Card (dùng JCA của JDK), điều khiển bằng chính
`SmartCardWork` của phần mềm máy trạm, bộ đệm APDU 133 byte. 72/72 trường hợp đạt, gồm:
phát hành (bị từ chối khi chưa nạp khóa admin), sai/đúng PIN, mã hóa – giải mã thông tin & ảnh, mất phiên khi chọn lại applet, nạp tiền,
thanh toán, **từ chối khi không đủ tiền (số dư không đổi)**, tràn số dư, chữ ký biên lai (kể cả biên lai bị sửa),
đổi PIN (vẫn giải mã được dữ liệu cũ), **khóa 3 lần sai – vẫn khóa khi PIN đúng, sau 1 ngày, sau 1 năm**,
**mở khóa: khóa admin giả bị từ chối, chưa xin nonce bị từ chối, phát lại chữ ký cũ bị từ chối, admin thật mở được**,
không thay được khóa admin sau khi phát hành,
**quên PIN – admin đặt lại PIN: khóa admin giả không lấy được DEK, chữ ký đặt lại giả bị từ chối, khối PIN mã hóa sai khóa thẻ bị từ chối;
sau khi đặt lại: PIN cũ hỏng, PIN mới giải mã được thông tin + ảnh, số dư giữ nguyên, chủ thẻ đổi lại PIN riêng được**.

Tài khoản & phân quyền (27/27 đạt): vai trò tự động theo tài khoản, sai mật khẩu bị từ chối, nhân viên **không** mở khóa được thẻ,
admin mở được; đổi mật khẩu admin vẫn mở được (khóa bí mật được bọc lại); admin mới tạo cũng mở được; nhân viên không tạo được tài khoản;
file CSDL không chứa mật khẩu dạng rõ; mở lại phần mềm vẫn mở khóa được thẻ cũ; nhật ký ghi lại thao tác mở khóa;
nhân viên **không** đặt lại PIN được, admin đặt lại được và nhật ký không chứa PIN mới.

CSDL SQLite được kiểm thử cùng thẻ giả lập (11/11 đạt): lưu/đọc khóa công khai và xác thực RSA bằng khóa trong CSDL,
lưu giao dịch thành công / bị từ chối, tồn kho chỉ giảm khi thanh toán thành công, lưu thông báo.
Sinh PIN tự động: 20.000 lần sinh đều đúng 6 chữ số, không có PIN yếu; luồng phát hành bằng PIN sinh tự động →
đăng nhập → đổi PIN (PIN cũ bị từ chối, PIN mới dùng được) → đạt; nhật ký APDU không chứa PIN.
Giao diện đã mở được với CSDL thật, ảnh chụp các tab nằm trong [docs/screenshots/](docs/screenshots/).

Backend đăng ký thẻ (19/19 đạt): tạo yêu cầu, nhập sai nhiều lần không bị chặn nhầm, tên quá dài / ảnh lỗi / sai Content-Type bị từ chối,
CORS preflight, admin thấy yêu cầu chờ, thông tin vừa bộ nhớ thẻ, đánh dấu đã phát hành (không phát hành lại lần 2), tra cứu thấy mã thẻ,
từ chối kèm lý do, SĐT đã xử lý gửi lại được, mã yêu cầu rác trả 404. Trang web đã chạy thử gửi yêu cầu kèm ảnh + tra cứu trên trình duyệt;
tab Phát hành thẻ nạp được yêu cầu (cả ảnh) vào form.

Oracle Java Card Simulator 26.1 (mục 6): applet chuyển đổi sang CAP bằng converter 26.1 với 0 lỗi / 0 cảnh báo;
script `3-khoi-dong-the-ao.bat` đã chạy trên máy thật: khởi động simulator, nạp (load + install) applet và SELECT trả `9000`.

## 8. Giới hạn & hướng phát triển

- Dùng RSA-1024/SHA-1 để tương thích tài liệu TH6; thẻ thật nên dùng RSA-2048/SHA-256.
- Khi đặt lại PIN, DEK của thẻ có mặt trong RAM máy trạm của admin trong chốc lát (rồi bị xóa); hệ thống thật nên giải mã ký gửi trong HSM.
- Khóa bí mật admin nằm trong CSDL máy trạm (đã mã hóa); hệ thống thật nên để trong thẻ admin riêng hoặc HSM.
- Backend chạy HTTP thường (phù hợp demo / mạng LAN); triển khai thật nên đặt sau reverse proxy có **HTTPS** và xác thực SĐT bằng OTP.
- Có thể bổ sung: lưu lịch sử giao dịch ngay trên thẻ, hạn mức thanh toán theo ngày, tích điểm thành viên.

## 9. Backend cho người dùng tạo thẻ

### 9.1 Luồng hoạt động

```
Người dùng (web / app)         Backend (server.bat)            Máy trạm admin (run.bat)
──────────────────────         ────────────────────            ────────────────────────
Điền thông tin + ảnh   ──POST──▶ kiểm tra, nén ảnh 8 KB,
                                 sinh mã yêu cầu + mã KH  ──▶  card_requests (PENDING)
◀── mã yêu cầu YCxxxxxxxx                                       │ tab "Phát hành thẻ":
                                                                │ chọn yêu cầu → Nạp vào form
Mang giấy tờ + mã đến quầy  ─────────────────────────────────▶ │ kiểm tra giấy tờ → Phát hành
                                                                ▼ (PIN sinh ngẫu nhiên, hiện 1 lần)
Tra cứu ──GET──▶ trạng thái ISSUED + mã thẻ  ◀──────────────── ISSUED / REJECTED (kèm lý do)
```

- Backend **không ghi thẻ và không sinh PIN**: ghi thẻ bắt buộc có đầu đọc + khóa bí mật admin tại quầy, nên mọi cơ chế bảo mật ở mục 4 giữ nguyên. Backend chỉ thay cho bước nhập tay thông tin.
- Backend và máy trạm **dùng chung file** `host/data/marketcard.db` (đã bật `busy_timeout` để hai tiến trình không tranh khóa).

### 9.2 Chạy backend

```powershell
cd F:\Marketcard\host
.\build.bat
.\server.bat
```

Mặc định nghe cổng **8080** → mở `http://localhost:8080/` để đăng ký / tra cứu. Tham số tùy chọn:
`.\server.bat --port 9000 --host 127.0.0.1 --db data/marketcard.db`.
Máy khác trong mạng LAN truy cập bằng `http://<IP máy chạy server>:8080/` (cho phép cổng trong Windows Firewall).

### 9.3 API

| Phương thức | Đường dẫn | Mô tả |
|---|---|---|
| `GET` | `/` | Trang web đăng ký tạo thẻ + tra cứu |
| `GET` | `/api/health` | Kiểm tra server |
| `POST` | `/api/card-requests` | Tạo yêu cầu (JSON, xem dưới) → `201` |
| `GET` | `/api/card-requests/{mã}?phone={sđt}` | Tra cứu trạng thái (phải đúng cả mã và SĐT) |

Tạo yêu cầu:

```json
POST /api/card-requests
Content-Type: application/json

{ "fullName": "Nguyễn Văn An", "birthDate": "15/03/1998", "phone": "0912345678",
  "address": "12 Lê Lợi, Q1", "photo": "data:image/jpeg;base64,..." }
```

```json
201 { "requestCode": "YCTTB6A6KX", "customerCode": "KH2612175217", "status": "PENDING",
      "statusText": "Đang chờ phát hành tại quầy", "hasPhoto": true, "createdAt": "...", "message": "..." }
```

Tra cứu khi đã phát hành trả thêm `cardId`; khi bị từ chối trả thêm `reason`. Lỗi luôn có dạng `{ "error": "..." }`.

| Mã | Khi nào |
|---|---|
| `400` | Thiếu họ tên, SĐT sai (10–11 số, bắt đầu 0), ngày sinh sai `dd/MM/yyyy`, quá dài so với bộ nhớ thẻ (224 byte), ảnh lỗi, JSON lỗi |
| `404` | Sai mã yêu cầu hoặc SĐT |
| `409` | SĐT đã có yêu cầu đang chờ |
| `413` | Body > 2 MB |
| `415` | Không phải `application/json` |
| `429` | Một IP tạo quá 5 yêu cầu thành công trong 10 phút |

Bảo vệ: chỉ lưu dữ liệu tối thiểu, ảnh được nén lại phía server (kiểm tra kích thước ảnh **trước** khi giải nén), mã yêu cầu ngẫu nhiên 8 ký tự (`SecureRandom`) và phải kèm đúng SĐT mới tra cứu được, trả lỗi 409 không làm lộ mã yêu cầu cũ. API có header CORS nên app di động / web khác gọi được.

### 9.4 Admin xử lý yêu cầu

Tab **Phát hành thẻ** (chỉ admin) có thêm khung **Yêu cầu tạo thẻ từ khách hàng**, tự làm mới mỗi 20 giây:

- **Nạp vào form phát hành** (hoặc nhấp đúp): điền mã KH, họ tên, ngày sinh, SĐT, địa chỉ, ảnh. Admin kiểm tra giấy tờ, sửa nếu cần, rồi bấm **Khởi tạo / Phát hành thẻ** như bình thường. Phát hành xong yêu cầu chuyển `ISSUED` kèm mã thẻ, nhật ký ghi *Hoàn tất yêu cầu online*.
- **Từ chối yêu cầu**: nhập lý do (khách thấy khi tra cứu), nhật ký ghi *Từ chối yêu cầu online*.
- **Xóa form**: bỏ yêu cầu đang nạp, quay lại phát hành trực tiếp tại quầy.
