package marketcard.app;

import java.util.ArrayList;
import java.util.List;
import javax.smartcardio.Card;
import javax.smartcardio.CardChannel;
import javax.smartcardio.CardTerminal;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javax.smartcardio.TerminalFactory;

/**
 * Ket noi the qua PC/SC (dau doc that, dau doc ao cua JCIDE hoac "Oracle Java Card PCSC Reader"),
 * lam theo tai lieu Connect.pdf: terminal.connect("T=0") -> getBasicChannel().
 */
public class PcscTransport implements CardTransport {

    private final CardTerminal terminal;
    private final Card card;
    private final CardChannel channel;

    public PcscTransport(CardTerminal terminal) throws Exception {
        this.terminal = terminal;
        Card c;
        try {
            c = terminal.connect("T=0");
        } catch (Exception e) {
            // Mot so dau doc chi ho tro T=1
            c = terminal.connect("*");
        }
        this.card = c;
        this.channel = card.getBasicChannel();
    }

    /** Liet ke ten cac dau doc dang co tren may. */
    public static List<String> listReaders() {
        List<String> names = new ArrayList<>();
        try {
            TerminalFactory factory = TerminalFactory.getDefault();
            for (CardTerminal t : factory.terminals().list()) {
                names.add(t.getName());
            }
        } catch (Exception ignored) {
            // khong co dich vu PC/SC hoac khong co dau doc
        }
        return names;
    }

    /**
     * Dau doc nen chon san: dau doc bao co the; neu khong co thi dau doc tiep xuc
     * ("Contact Reader", khong phai "Contactless") - noi JCIDE thuong cam the ao;
     * hoac dau doc "Oracle Java Card PCSC Reader" cua Oracle Java Card Simulator.
     * Luu y: dau doc ao cua JCIDE co the bao isCardPresent() = false du van ket noi duoc.
     */
    public static String preferredReader() {
        try {
            List<CardTerminal> list = TerminalFactory.getDefault().terminals().list();
            for (CardTerminal t : list) {
                if (isPresent(t)) {
                    return t.getName();
                }
            }
            for (CardTerminal t : list) {
                if (isOracleSim(t)) {
                    return t.getName();
                }
            }
            for (CardTerminal t : list) {
                if (isContact(t)) {
                    return t.getName();
                }
            }
        } catch (Exception ignored) {
            // khong co dich vu PC/SC
        }
        return null;
    }

    /**
     * Mo ket noi: thu KET NOI THAT (terminal.connect nhu Connect.pdf) vao dau doc da chon,
     * neu that bai thi thu lan luot cac dau doc con lai (uu tien dau doc tiep xuc).
     * Khong dua vao isCardPresent() vi dau doc ao co the bao sai.
     */
    public static PcscTransport open(String readerName) throws Exception {
        TerminalFactory factory = TerminalFactory.getDefault();
        List<CardTerminal> terminals = factory.terminals().list();
        if (terminals.isEmpty()) {
            throw new Exception("Không tìm thấy đầu đọc thẻ nào. Hãy chạy thẻ ảo (javacard\\3-khoi-dong-the-ao.bat hoặc JCIDE) / cắm đầu đọc.");
        }
        List<CardTerminal> order = new ArrayList<>();
        for (CardTerminal t : terminals) {
            if (t.getName().equals(readerName)) {
                order.add(t);
            }
        }
        for (CardTerminal t : terminals) {
            if (!order.contains(t) && isOracleSim(t)) {
                order.add(t);
            }
        }
        for (CardTerminal t : terminals) {
            if (!order.contains(t) && isContact(t)) {
                order.add(t);
            }
        }
        for (CardTerminal t : terminals) {
            if (!order.contains(t)) {
                order.add(t);
            }
        }
        StringBuilder errors = new StringBuilder();
        for (CardTerminal t : order) {
            try {
                return new PcscTransport(t);
            } catch (Exception e) {
                errors.append("\n  • ").append(t.getName()).append(": ").append(e.getMessage());
            }
        }
        throw new Exception("Không kết nối được thẻ ở đầu đọc nào:" + errors + "\n\n"
                + "Nếu dùng Oracle Java Card Simulator (javacard\\3-khoi-dong-the-ao.bat):\n"
                + "  • Cửa sổ \"Oracle Java Card Simulator\" phải đang mở, script báo \"THE AO SAN SANG\".\n"
                + "  • Đầu đọc \"Oracle Java Card PCSC Reader 0\" phải có (chạy 1-cai-dat-mot-lan.bat nếu chưa).\n"
                + "  • Nếu báo không có applet (6A82): chạy lại 3-khoi-dong-the-ao.bat.\n"
                + "Nếu dùng JCIDE:\n"
                + "  1. Đã Build và bấm Run (hoặc Debug), không bấm Stop.\n"
                + "  2. Debug Shell phải in dòng \"You can send apdu with PC/SC interface now\".\n"
                + "     Nếu thấy \"Connect ... port failed. Please disconnect JAVACOS Virtual ...\" thì\n"
                + "     hãy tắt chương trình khác đang giữ đầu đọc (pyApduTool, bản MarketCard khác...),\n"
                + "     bấm Stop rồi Run lại.\n"
                + "Sau đó bấm \"Làm mới\" và \"Kết nối\" lại.");
    }

    private static boolean isOracleSim(CardTerminal t) {
        return t.getName().toLowerCase().contains("oracle java card");
    }

    private static boolean isContact(CardTerminal t) {
        String n = t.getName().toLowerCase();
        return n.contains("contact") && !n.contains("contactless");
    }

    private static boolean isPresent(CardTerminal t) {
        try {
            return t.isCardPresent();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public byte[] transmit(byte[] command) throws Exception {
        ResponseAPDU r = channel.transmit(new CommandAPDU(command));
        return r.getBytes();
    }

    @Override
    public String name() {
        return terminal.getName() + " (" + card.getProtocol() + ")";
    }

    @Override
    public void close() {
        try {
            card.disconnect(false);
        } catch (Exception ignored) {
        }
    }
}
