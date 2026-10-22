package com.gymcrm.workload.messaging;

import com.gymcrm.workload.dto.WorkloadUpdateRequest;

import java.util.Map;

/**
 * Lo que sale de leer un mensaje de la cola: un aviso valido, o un mensaje que no se puede usar. Son dos casos de un
 * resultado normal, no una excepcion: un mensaje invalido es algo que ocurre y tiene un destino (la cola de mensajes
 * muertos), y asi el listener lo trata con un {@code switch} en vez de depender de como Spring reacciona a un error.
 */
public sealed interface InboundWorkloadMessage {

    /** Un aviso completo, con todos sus campos requeridos. */
    record Valid(WorkloadUpdateRequest request) implements InboundWorkloadMessage {
    }

    /**
     * Un mensaje que NUNCA se podra procesar, por mas que se reintente: JSON roto, sin tipo, con un campo ilegible o
     * con informacion requerida ausente.
     *
     * @param rawBody    el cuerpo tal como llego (null si no era texto), para que quien revise la DLQ vea que se mando
     * @param reason     por que no sirve, sin el contenido del mensaje
     * @param properties las propiedades utiles del mensaje original ({@code _type}, {@code JMSXGroupID}, {@code transactionId})
     */
    record Invalid(String rawBody, String reason, Map<String, String> properties) implements InboundWorkloadMessage {

        public Invalid {
            properties = Map.copyOf(properties);
        }
    }
}
