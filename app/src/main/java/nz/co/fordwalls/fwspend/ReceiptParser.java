package nz.co.fordwalls.fwspend;
import java.time.*;
import java.util.*;
import java.util.regex.*;
import java.math.BigDecimal;
final class ReceiptParser {
    static final Pattern AMOUNT=Pattern.compile("(?<![\\d.])\\$?\\s*([0-9]+(?:,[0-9]{3})*\\.[0-9]{2})(?!\\d)");
    static final Pattern DATE=Pattern.compile("\\b(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4}|\\d{2})\\b");
    static final Pattern ISO=Pattern.compile("\\b(20\\d{2})-(\\d{2})-(\\d{2})\\b");
    static final Pattern TIME=Pattern.compile("\\b([01]?\\d|2[0-3]):([0-5]\\d)(?::[0-5]\\d)?\\s*(AM|PM)?\\b",Pattern.CASE_INSENSITIVE);
    static class Result {String amount,merchant; LocalDate date;LocalTime time;}
    static Result parse(String raw){
        Result r=new Result();String[] lines=raw.split("\\R");int best=0;boolean ambiguous=false;
        for(int i=0;i<lines.length;i++){
            String line=lines[i].trim(), lower=line.toLowerCase(Locale.ROOT);
            if(r.merchant==null && i<6 && line.matches(".*[A-Za-z]{2,}.*")&&!lower.matches(".*(tax invoice|receipt|eftpos|gst|www\\.|transaction|welcome|duplicate|customer copy).*"))r.merchant=line;
            int score=0;
            if(!lower.matches(".*(sub\\s*total|gst|tax|saving|discount|change|cash tendered|cash received|balance|rounding|items).*")){
                if(lower.matches(".*\\b(grand\\s*total|total\\s*(paid|due|payable|incl|including)|amount\\s*(paid|due|payable))\\b.*"))score=4;
                else if(lower.matches(".*\\b(total|purchase)\\b.*"))score=3;
                else if(lower.matches(".*\\b(eftpos|visa|mastercard|debit|credit)\\b.*"))score=2;
            }
            if(score>0 && score>=best){
                String candidate=lastAmount(line);
                if(candidate==null&&i+1<lines.length&&lines[i+1].trim().matches("\\$?\\s*[0-9,]+\\.[0-9]{2}"))candidate=lastAmount(lines[i+1]);
                if(candidate!=null){if(score>best){r.amount=candidate;best=score;ambiguous=false;}else if(!candidate.equals(r.amount)){ambiguous=true;}}
            }
            if(r.date==null){try{Matcher iso=ISO.matcher(line),d=DATE.matcher(line);if(iso.find())r.date=LocalDate.of(Integer.parseInt(iso.group(1)),Integer.parseInt(iso.group(2)),Integer.parseInt(iso.group(3)));else if(d.find()){int y=Integer.parseInt(d.group(3));r.date=LocalDate.of(y<100?2000+y:y,Integer.parseInt(d.group(2)),Integer.parseInt(d.group(1)));}}catch(DateTimeException|NumberFormatException ignored){}}
            if(r.time==null){Matcher t=TIME.matcher(line);if(t.find()){int h=Integer.parseInt(t.group(1)),m=Integer.parseInt(t.group(2));String ap=t.group(3);if(ap!=null)h=h%12+(ap.equalsIgnoreCase("PM")?12:0);r.time=LocalTime.of(h,m);}}
        }
        if(ambiguous)r.amount=null;
        return r;
    }
    static String lastAmount(String line){Matcher m=AMOUNT.matcher(line);String a=null;while(m.find()){String v=m.group(1).replace(",","");if(new BigDecimal(v).signum()>0)a=v;}return a;}
}
