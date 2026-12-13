package nz.co.fordwalls.fwspend;
final class ExportText {
    static String cell(String value){
        String s=value==null?"":value;
        String stripped=s.replaceFirst("^[\\s\\p{Z}\\p{Cc}]+","");
        if(s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n")||(!stripped.isEmpty()&&"=+-@".indexOf(stripped.charAt(0))>=0))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
}
