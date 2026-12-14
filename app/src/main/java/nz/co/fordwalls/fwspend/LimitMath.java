package nz.co.fordwalls.fwspend;
import java.time.*;
import java.math.*;
import java.util.Locale;
final class LimitMath {
    static String key(String raw){return raw.trim().toLowerCase(Locale.ROOT);}
    static LocalDate start(LocalDate day,int period){if(period==0)return day.minusDays(day.getDayOfWeek().getValue()-1);if(period==1)return day.withDayOfMonth(1);throw new IllegalArgumentException("Period");}
    static BigDecimal usedPercent(BigDecimal spent,BigDecimal limit){return spent.multiply(BigDecimal.valueOf(100)).divide(limit,1,RoundingMode.HALF_UP);}
    static long nextAlarm(ZonedDateTime now,int minute){
        if(minute<0||minute>=1440)throw new IllegalArgumentException("Time");
        LocalTime t=LocalTime.of(minute/60,minute%60);
        ZonedDateTime next=now.toLocalDate().atTime(t).atZone(now.getZone());
        if(!next.isAfter(now))next=now.toLocalDate().plusDays(1).atTime(t).atZone(now.getZone());
        return next.toInstant().toEpochMilli();
    }
}
