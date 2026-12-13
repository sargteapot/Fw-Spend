package nz.co.fordwalls.fwspend;
import java.time.*;
import java.util.*;
public class SpendMathTest{
 static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  LocalDate day=LocalDate.of(2026,12,14);
  eq(SpendMath.start(day,1),day);eq(SpendMath.start(day.minusDays(1),1),day.minusWeeks(1));
  eq(SpendMath.start(day,0),LocalDate.of(2026,12,1));eq(SpendMath.previous(SpendMath.start(day,2),2),LocalDate.of(2025,1,1));
  eq(SpendMath.shift(SpendMath.bucket(day,2),2,-11),LocalDate.of(2026,1,1));
  LocalDate jan=LocalDate.of(2026,1,31),feb=SpendMath.nextDue(jan,3,31);
  eq(feb,LocalDate.of(2026,2,28));eq(SpendMath.nextDue(feb,3,31),LocalDate.of(2026,3,31));
  eq(SpendMath.firstOnOrAfter(jan,LocalDate.of(2026,3,1),3,31),LocalDate.of(2026,3,31));
  eq(SpendMath.firstOnOrAfter(LocalDate.of(2024,2,29),LocalDate.of(2028,2,1),4,29),LocalDate.of(2028,2,29));
  eq(SpendMath.forecast(day.minusDays(8),day,day.plusDays(7),1,1),Arrays.asList(day.plusDays(6)));
  eq(SpendMath.forecast(day.minusDays(1),day,day.plusDays(30),0,1),Collections.emptyList());
  eq(SpendMath.forecast(day,day,day.plusDays(14),2,1),Arrays.asList(day,day.plusDays(14)));
  ZoneId nz=ZoneId.of("Pacific/Auckland");LocalDate dst=LocalDate.of(2026,9,27);
  eq(SpendMath.boundary(dst.plusDays(1),nz)-SpendMath.boundary(dst,nz),23L*3600000);
 }
}
