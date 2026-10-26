package com.gymcrm.workload.messaging;

import com.gymcrm.workload.domain.ActionType;
import com.gymcrm.workload.dto.WorkloadUpdateRequest;
import com.gymcrm.workload.service.TrainerTrainingSummaryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class WorkloadMessageListenerTest {

    private static final WorkloadUpdateRequest REQUEST = new WorkloadUpdateRequest("Carlos.Diaz", "Carlos", "Diaz", true,
            LocalDate.of(2026, 10, 16), 45, ActionType.ADD);

    private final TrainerTrainingSummaryService service = mock(TrainerTrainingSummaryService.class);
    private final DeadLetterPublisher deadLetters = mock(DeadLetterPublisher.class);
    private final WorkloadMessageListener listener = new WorkloadMessageListener(service, deadLetters);

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    @DisplayName("un aviso valido se aplica, con el id del mensaje, y no toca la DLQ")
    void valido_seAplicaConElIdDelMensaje() {
        listener.onMessage(new InboundWorkloadMessage.Valid(REQUEST), "ID:host-1:1", null);

        verify(service).updateWorkload(REQUEST, "ID:host-1:1");
        verifyNoInteractions(deadLetters);
    }

    @Test
    @DisplayName("un mensaje invalido va a la DLQ y NO se aplica nada")
    void invalido_vaALaDlq() {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid("{roto", "motivo", Map.of());

        listener.onMessage(invalid, "ID:host-1:2", null);

        verify(deadLetters).publish(invalid, "ID:host-1:2");
        verify(service, never()).updateWorkload(any(), anyString());
    }

    @Test
    @DisplayName("mientras se procesa, el transactionId del mensaje esta en el MDC, y despues se limpia")
    void adoptaElTransactionIdDelMensaje() {
        AtomicReference<String> seen = new AtomicReference<>();
        doAnswer(invocation -> {
            seen.set(MDC.get("transactionId"));
            return null;
        }).when(service).updateWorkload(any(), anyString());

        listener.onMessage(new InboundWorkloadMessage.Valid(REQUEST), "ID:1", "tx-abcdef12");

        assertThat(seen.get()).isEqualTo("tx-abcdef12");
        assertThat(MDC.get("transactionId")).isNull();
    }

    @Test
    @DisplayName("un transactionId con forma de ataque (saltos de linea) se descarta y se genera uno propio")
    void descartaUnTransactionIdSospechoso() {
        AtomicReference<String> seen = new AtomicReference<>();
        doAnswer(invocation -> {
            seen.set(MDC.get("transactionId"));
            return null;
        }).when(service).updateWorkload(any(), anyString());

        listener.onMessage(new InboundWorkloadMessage.Valid(REQUEST), "ID:1", "falso\nINFO linea inventada");

        assertThat(seen.get()).doesNotContain("falso").doesNotContain("\n").hasSize(36);
    }

    @Test
    @DisplayName("sin transactionId en el mensaje se genera uno, para que igual se pueda seguir en el log")
    void sinTransactionId_segeneraUno() {
        AtomicReference<String> seen = new AtomicReference<>();
        doAnswer(invocation -> {
            seen.set(MDC.get("transactionId"));
            return null;
        }).when(service).updateWorkload(any(), anyString());

        listener.onMessage(new InboundWorkloadMessage.Valid(REQUEST), "ID:1", null);

        assertThat(seen.get()).hasSize(36);
    }

    @Test
    @DisplayName("si aplicar el aviso falla, la excepcion sale (para que el broker lo reentregue) y el MDC queda limpio")
    void siFalla_laExcepcionSaleYElMdcSeLimpia() {
        doThrow(new IllegalStateException("la base no responde")).when(service).updateWorkload(any(), anyString());

        assertThatThrownBy(() -> listener.onMessage(new InboundWorkloadMessage.Valid(REQUEST), "ID:1", "tx-abcdef12"))
                .isInstanceOf(IllegalStateException.class);

        assertThat(MDC.get("transactionId")).isNull();
    }

    @Test
    @DisplayName("si publicar en la DLQ falla, la excepcion sale: el mensaje original no se pierde")
    void siFallaLaDlq_laExcepcionSale() {
        InboundWorkloadMessage.Invalid invalid = new InboundWorkloadMessage.Invalid("x", "m", Map.of());
        doThrow(new IllegalStateException("broker caido")).when(deadLetters).publish(invalid, "ID:1");

        assertThatThrownBy(() -> listener.onMessage(invalid, "ID:1", null)).isInstanceOf(IllegalStateException.class);
    }
}
