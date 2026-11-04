package com.gymcrm.workload.component.support;

/**
 * Un trainer tal como lo ve este servicio: lo que gym-crm le avisa en cada mensaje. El username y el apellido llevan el
 * sufijo del escenario (ver {@link ScenarioWorld#trainer}), asi dos escenarios que hablan de "Carlos Diaz" no se pisan.
 */
public record Trainer(String username, String firstName, String lastName) {
}
