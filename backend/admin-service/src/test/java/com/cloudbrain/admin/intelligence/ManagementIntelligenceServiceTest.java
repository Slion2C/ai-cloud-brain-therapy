package com.cloudbrain.admin.intelligence;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.RegistrationInternalClient.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ManagementIntelligenceServiceTest {
    private final LocalDate end=LocalDate.of(2026,9,20);
    @Test void weekdayForecastRequiresCompleteHistoryAndKeepsActualZeros() {
        var dates=new ArrayList<String>();var values=new ArrayList<Long>();
        for(int i=55;i>=0;i--) {var date=end.minusDays(i);dates.add(date.toString());values.add(date.getDayOfWeek().getValue()==7?0L:date.getDayOfWeek().getValue()*10L);}
        var forecast=ManagementIntelligenceService.forecast(new VisitTrendStatistics("人次",dates,List.of(new TrendSeries("挂号量",values))),end);
        assertThat(forecast.status()).isEqualTo("AVAILABLE");
        assertThat(forecast.points()).extracting(ManagementIntelligenceService.ForecastPoint::value).containsExactly(10L,20L,30L,40L,50L,60L,0L);
        assertThat(forecast.points().get(0).date()).isEqualTo(end.plusDays(1));
        dates.remove(0);values.remove(0);
        assertThat(ManagementIntelligenceService.forecast(new VisitTrendStatistics("人次",dates,List.of(new TrendSeries("挂号量",values))),end).status()).isEqualTo("INSUFFICIENT_DATA");
    }
    @Test void invalidAndOversizedScopesAreRejected() {
        assertThatThrownBy(()->ManagementIntelligenceService.validate(new ManagementIntelligenceService.Scope(null,end,end,null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->ManagementIntelligenceService.validate(new ManagementIntelligenceService.Scope("OVERVIEW",end,end.minusDays(1),null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(()->ManagementIntelligenceService.validate(new ManagementIntelligenceService.Scope("OVERVIEW",end.minusDays(367),end,null))).isInstanceOf(BusinessException.class);
    }
}
