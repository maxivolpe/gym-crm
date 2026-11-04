package com.gymcrm.testsupport.cucumber;

import com.gymcrm.testsupport.http.ApiResponse;

import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lo que TODO "mundo del escenario" tiene en comun, para que cada modulo de test lo escriba una sola vez: la ultima
 * respuesta, el dato anotado para comparar despues, el sufijo propio del escenario y el reemplazo de los {@code {Nombre}}
 * de un camino o un cuerpo. Cada modulo agrega lo suyo (sus personas, sus colas, sus tokens) y dice, en
 * {@link #resolvePlaceholder(String)}, a que dato real corresponde un nombre del feature.
 *
 * <p><b>Nombres unicos.</b> Las bases de los servicios las comparten todos los escenarios de la corrida: si dos hablaran de
 * "Ana Lopez" se pisarian los datos. Para que cada escenario sea independiente (FIRST), el feature habla de "Ana Lopez" y el
 * mundo le agrega al apellido el {@link #suffix() sufijo} del escenario; los pasos hacen esa traduccion y el feature no se
 * entera.</p>
 */
public abstract class AbstractScenarioWorld implements ScenarioContext {

    private static final String LETTERS = "abcdefghijklmnopqrstuvwxyz";
    private static final int SUFFIX_LENGTH = 6;
    // {Nombre Apellido}: sin llaves ni comillas adentro, asi las llaves de un cuerpo JSON ({"a":1}, {}) nunca coinciden.
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}\"]+)}");

    private final String suffix = randomLetters();
    private ApiResponse response;
    private String note;

    /** Seis letras al azar, propias de este escenario. */
    protected String suffix() {
        return suffix;
    }

    /** El username real de la persona que el feature llama {@code name} ("Ana Lopez"), en este escenario. */
    protected abstract String resolvePlaceholder(String name);

    @Override
    public void respondedWith(ApiResponse latest) {
        this.response = latest;
    }

    @Override
    public ApiResponse response() {
        if (response == null) {
            throw new IllegalStateException("Todavia no se hizo ningun pedido en este escenario");
        }
        return response;
    }

    @Override
    public void note(String value) {
        this.note = value;
    }

    @Override
    public String note() {
        if (note == null) {
            throw new IllegalStateException("El escenario no anoto ningun dato para comparar");
        }
        return note;
    }

    @Override
    public String expand(String text) {
        Matcher placeholder = PLACEHOLDER.matcher(text);
        StringBuilder expanded = new StringBuilder();
        while (placeholder.find()) {
            placeholder.appendReplacement(expanded, Matcher.quoteReplacement(resolvePlaceholder(placeholder.group(1))));
        }
        return placeholder.appendTail(expanded).toString();
    }

    private static String randomLetters() {
        StringBuilder letters = new StringBuilder(SUFFIX_LENGTH);
        for (int i = 0; i < SUFFIX_LENGTH; i++) {
            letters.append(LETTERS.charAt(ThreadLocalRandom.current().nextInt(LETTERS.length())));
        }
        return letters.toString();
    }
}
