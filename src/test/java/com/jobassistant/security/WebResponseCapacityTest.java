package com.jobassistant.security;

import com.jobassistant.config.WebAsyncConfiguration;
import com.jobassistant.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

class WebResponseCapacityTest {
    @Test void archiveWorkersAndQueueAreBoundedAndRejectionIsRetryable()throws Exception{
        var executor=new WebAsyncConfiguration().webResponseExecutor();executor.initialize();var hold=new CountDownLatch(1);
        try{
            Runnable work=()->{try{hold.await();}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}};
            for(int i=0;i<12;i++)executor.execute(work);
            assertThatThrownBy(()->executor.execute(work)).isInstanceOf(RejectedExecutionException.class);
            var response=new GlobalExceptionHandler().handleBusy(new RejectedExecutionException(),new MockHttpServletRequest("GET","/api/v1/account/export"));
            assertThat(response.getStatusCode().value()).isEqualTo(503);
        }finally{hold.countDown();executor.shutdown();}
    }
}
