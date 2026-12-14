package nz.co.fordwalls.fwspend;
import java.time.*;
import java.math.BigDecimal;
public class LimitMathTest{
 static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  LocalDate d=LocalDate.of(2026,12,14);eq(LimitMath.start(d,0),d);eq(LimitMath.start(d.minusDays(1),0),d.minusWeeks(1));eq(LimitMath.start(d,1),LocalDate.of(2026,12,1));eq(LimitMath.key(" Fuel "),"fuel");
  eq(LimitMath.usedPercent(new BigDecimal("125"),new BigDecimal("100")),new BigDecimal("125.0"));
  ZoneId z=ZoneId.of("Pacific/Auckland");ZonedDateTime now=d.atTime(7,0).atZone(z);eq(LimitMath.nextAlarm(now,480),d.atTime(8,0).atZone(z).toInstant().toEpochMilli());eq(LimitMath.nextAlarm(now.plusHours(1),480),d.plusDays(1).atTime(8,0).atZone(z).toInstant().toEpochMilli());
 }
}
