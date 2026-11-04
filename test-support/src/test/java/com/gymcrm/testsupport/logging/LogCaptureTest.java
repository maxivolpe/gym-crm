package com.gymcrm.testsupport.logging;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import static org.assertj.core.api.Assertions.assertThat;

class LogCaptureTest {

    private static final Logger LOG = LoggerFactory.getLogger(LogCaptureTest.class);

    @Test
    @DisplayName("junta lo que se loguea mientras esta activo, con su nivel y el MDC del hilo")
    void capturesMessagesWithLevelAndMdc() {
        LogCapture capture = new LogCapture();
        capture.start();
        try {
            MDC.put("transactionId", "tx-1");
            LOG.warn("algo paso con {}", "Ana");
        } finally {
            MDC.remove("transactionId");
            capture.stop();
        }

        assertThat(capture.lines()).anySatisfy(line -> {
            assertThat(line.level()).isEqualTo("WARN");
            assertThat(line.message()).isEqualTo("algo paso con Ana");
            assertThat(line.mdc()).containsEntry("transactionId", "tx-1");
        });
        assertThat(capture.messages()).contains("algo paso con Ana");
    }

    @Test
    @DisplayName("despues de detenerse ya no junta nada")
    void stopsCapturing() {
        LogCapture capture = new LogCapture();
        capture.start();
        capture.stop();

        LOG.warn("esto ya no se captura");

        assertThat(capture.messages()).doesNotContain("esto ya no se captura");
    }
}
