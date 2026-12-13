package nz.co.fordwalls.fwspend;
import java.time.LocalDate;
public class ReceiptParserTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        ReceiptParser.Result r=ReceiptParser.parse("Example Shop\n14/12/2026\nSubtotal 20.00\nGST 3.00\nTOTAL PAID 23.00");
        check("23.00".equals(r.amount));check(LocalDate.of(2026,12,14).equals(r.date));
        check(ReceiptParser.parse("TOTAL 12.00\nTOTAL 13.00").amount==null);
        check("15.00".equals(ReceiptParser.parse("TOTAL 12.00\nTOTAL 13.00\nAMOUNT PAID 15.00").amount));
        check("12.00".equals(ReceiptParser.parse("TOTAL 12.00\nTOTAL 12.00").amount));
    }
}
