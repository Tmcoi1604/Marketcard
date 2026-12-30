package marketcard.deploy;

import com.oracle.javacard.ams.AMService;
import com.oracle.javacard.ams.AMServiceFactory;
import com.oracle.javacard.ams.AMSession;
import com.oracle.javacard.ams.config.AID;
import com.oracle.javacard.ams.config.CAPFile;
import com.oracle.javacard.ams.script.APDUScript;
import java.io.FileInputStream;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Properties;
import javax.smartcardio.Card;
import javax.smartcardio.CardChannel;
import javax.smartcardio.CardTerminal;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import javax.smartcardio.TerminalFactory;

/**
 * Nap (load + install) applet MarketCard vao Oracle Java Card Simulator, thay cho buoc
 * "Load, Install, Select" bang tay trong Eclipse.
 *
 * <pre>
 * Tham so:
 *   -cap=&lt;file .cap&gt;          (bat buoc)
 *   -props=&lt;file khoa SCP&gt;    (bat buoc) ISD + khoa SCP03, trung voi khoa da nap bang Configurator
 *   -host=socket:localhost:9025  (mac dinh) hoac pcsc:&lt;ten dau doc&gt;
 *   -reinstall                 go applet cu (MAT DU LIEU THE) roi nap lai
 * </pre>
 */
public class DeployMarketCard {

    static final String ISD = "aid:A000000151000000";
    static final String CAP_AID = "aid:112233445500";        // package AID
    static final String APPLET_AID = "aid:11223344550000";   // phai trung SmartCardWork.APPLET_AID

    public static void main(String[] args) {
        int rc = 0;
        try {
            String capPath = arg(args, "cap", null);
            String propsPath = arg(args, "props", null);
            String host = arg(args, "host", "socket:localhost:9025");
            boolean reinstall = List.of(args).contains("-reinstall");

            Properties props = new Properties();
            try (FileInputStream in = new FileInputStream(propsPath)) {
                props.load(in);
            }
            AMService ams = AMServiceFactory.getInstance("GP2.2");
            ams.setProperties(props);
            CAPFile cap = CAPFile.from(capPath);

            CardTerminal t = terminal(host.split(":", 3));
            if (t == null || !t.waitForCardPresent(15000)) {
                System.out.println("[LOI] Khong ket noi duoc simulator (" + host + "). Simulator da chay chua?");
                System.exit(2);
            }
            Card card = t.connect("*");
            CardChannel ch = card.getBasicChannel();
            System.out.println("Da ket noi: " + t.getName());

            boolean installed = select(ch).getSW() == 0x9000;
            if (installed && !reinstall) {
                System.out.println("Applet MarketCard da co tren the ao -> giu nguyen du lieu.");
            } else {
                if (installed || reinstall) {
                    try {
                        run(ch, ams.openSession(ISD).uninstall(APPLET_AID).unload(CAP_AID).close());
                        System.out.println("Da go applet cu.");
                    } catch (Exception e) {
                        // chua tung nap -> bo qua
                    }
                }
                AMSession deploy = ams.openSession(ISD)
                        .load(CAP_AID, cap.getBytes())
                        .install(CAP_AID, APPLET_AID, APPLET_AID)
                        .close();
                run(ch, deploy);
                int sw = select(ch).getSW();
                if (sw != 0x9000) {
                    throw new IllegalStateException(String.format("SELECT applet tra ve %04X", sw));
                }
                System.out.println("Da nap applet MarketCard (AID 11 22 33 44 55 00 00) -> SW 9000.");
            }
            card.disconnect(true);
        } catch (Exception e) {
            System.out.println("[LOI] " + e);
            e.printStackTrace();
            rc = 1;
        }
        System.exit(rc);
    }

    private static ResponseAPDU select(CardChannel ch) throws Exception {
        return ch.transmit(new CommandAPDU(0x00, 0xA4, 0x04, 0x00, AID.from(APPLET_AID).toBytes(), 256));
    }

    private static void run(CardChannel ch, AMSession session) throws Exception {
        new APDUScript().append(session).run(ch, c -> c, r -> r.getSW1() != 0x90 && r.getSW1() != 0x61);
    }

    private static CardTerminal terminal(String[] p) throws Exception {
        if ("socket".equals(p[0])) {
            TerminalFactory tf = TerminalFactory.getInstance("SocketCardTerminalFactoryType",
                    List.of(new InetSocketAddress(p[1], Integer.parseInt(p[2]))), "SocketCardTerminalProvider");
            return tf.terminals().list().get(0);
        }
        if ("pcsc".equals(p[0])) {
            for (CardTerminal ct : TerminalFactory.getDefault().terminals().list()) {
                if (ct.getName().equals(p[1])) {
                    return ct;
                }
            }
        }
        return null;
    }

    private static String arg(String[] args, String name, String def) {
        String v = def;
        for (String a : args) {
            if (a.startsWith("-" + name + "=")) {
                v = a.substring(name.length() + 2);
            }
        }
        if (v == null || v.isEmpty()) {
            throw new IllegalArgumentException("Thieu tham so -" + name + "=...");
        }
        return v;
    }
}
