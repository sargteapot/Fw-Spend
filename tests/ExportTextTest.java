package nz.co.fordwalls.fwspend;
public class ExportTextTest {
    static void expect(String in,String out){if(!ExportText.cell(in).equals(out))throw new AssertionError(in);}
    public static void main(String[] args){
        expect("Shop, Ltd","\"Shop, Ltd\"");
        expect("a\"b","\"a\"\"b\"");
        expect("=1+1","\"'=1+1\"");
        expect("  @SUM(A1)","\"'  @SUM(A1)\"");
        expect("\t=1","\"'\t=1\"");
        expect("","\"\"");
        expect("line\nbreak","\"line\nbreak\"");
    }
}
