package nz.co.fordwalls.fwspend;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.math.BigDecimal;

final class SpendMath {
    static LocalDate start(LocalDate d,int period){
        if(period==0)return d.withDayOfMonth(1);
        if(period==1)return d.minusDays(d.getDayOfWeek().getValue()-1);
        if(period==2)return d.withDayOfYear(1);
        throw new IllegalArgumentException("Period");
    }
    static LocalDate previous(LocalDate start,int period){
        if(period==0)return start.minusMonths(1);
        if(period==1)return start.minusWeeks(1);
        if(period==2)return start.minusYears(1);
        throw new IllegalArgumentException("Period");
    }
    // Graph intervals are calendar-local and half-open; the current bucket is partial.
    static LocalDate bucket(LocalDate d,int mode){
        switch(mode){
            case 0:return d;
            case 1:return start(d,1);
            case 2:return start(d,0);
            case 3:return start(d,2);
            default:throw new IllegalArgumentException("Graph interval");
        }
    }
    static LocalDate shift(LocalDate d,int mode,long count){
        switch(mode){
            case 0:return d.plusDays(count);
            case 1:return d.plusWeeks(count);
            case 2:return d.plusMonths(count);
            case 3:return d.plusYears(count);
            default:throw new IllegalArgumentException("Graph interval");
        }
    }
    static long boundary(LocalDate d,ZoneId zone){return d.atStartOfDay(zone).toInstant().toEpochMilli();}
    static LocalDate nextDue(LocalDate d,int repeat,int anchor){
        if(repeat==1)return d.plusWeeks(1);
        if(repeat==2)return d.plusWeeks(2);
        if(repeat!=3&&repeat!=4)throw new IllegalArgumentException("Not recurring");
        LocalDate n=repeat==3?d.plusMonths(1):d.plusYears(1);
        return n.withDayOfMonth(Math.min(anchor,n.lengthOfMonth()));
    }
    // The next unpaid occurrence may be overdue. Project only future schedule
    // dates, never silently multiply the recorded overdue debt.
    static LocalDate firstOnOrAfter(LocalDate due,LocalDate today,int repeat,int anchor){
        if(!due.isBefore(today))return due;
        if(repeat==0)return null;
        LocalDate d;
        if(repeat==1||repeat==2){long step=repeat==1?7:14;long days=ChronoUnit.DAYS.between(due,today);return due.plusDays(((days+step-1)/step)*step);}
        if(repeat==3){long n=ChronoUnit.MONTHS.between(YearMonth.from(due),YearMonth.from(today));d=due.plusMonths(n);}
        else if(repeat==4){d=due.plusYears(today.getYear()-due.getYear());}
        else throw new IllegalArgumentException("Invalid repeat");
        d=d.withDayOfMonth(Math.min(anchor,d.lengthOfMonth()));
        return d.isBefore(today)?nextDue(d,repeat,anchor):d;
    }
    static List<LocalDate> forecast(LocalDate due,LocalDate today,LocalDate through,int repeat,int anchor){
        if(through.isBefore(today)||through.isAfter(today.plusDays(366)))throw new IllegalArgumentException("Forecast window");
        ArrayList<LocalDate> result=new ArrayList<>();
        LocalDate d=firstOnOrAfter(due,today,repeat,anchor);
        while(d!=null&&!d.isAfter(through)){result.add(d);if(repeat==0)break;d=nextDue(d,repeat,anchor);}
        return result;
    }
}
