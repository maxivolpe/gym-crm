import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.ExplainVerbosity;
import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cliente de prueba de MongoDB para scripts/verify-platform.sh (la instalacion de MongoDB Community no trae mongosh). Se
 * ejecuta desde el codigo fuente, con los jars del driver que trae el jar del microservicio:
 *
 *   java -cp "jars/*" MongoProbe.java <comando> <uri> <base> <coleccion> [argumentos]
 *
 * Comandos (cada resultado sale en una linea con prefijo, para filtrarlo con grep):
 *   indexes                       INDEX <nombre> keys=<claves> unique=<true|false>
 *   plan <nombre> <apellido>      PLAN <IXSCAN|COLLSCAN> index=<nombre del indice>  (busqueda por nombre Y apellido)
 *   plan-last-only <apellido>     PLAN ...                                          (solo por apellido)

 *   plan-id <id>                  PLAN ...                                          (por _id, o sea por username)
 *   doc <id>                      DOC <el documento en JSON>
 *   count                         COUNT <cantidad de documentos>
 *   drop                          DROPPED <base>
 */
public class MongoProbe {

    private static final JsonWriterSettings JSON = JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build();

    public static void main(String[] args) {
        if (args.length < 4) {
            System.err.println("uso: MongoProbe <comando> <uri> <base> <coleccion> [argumentos]");
            System.exit(2);
        }
        String command = args[0];
        try (MongoClient client = MongoClients.create(args[1])) {
            MongoCollection<Document> collection = client.getDatabase(args[2]).getCollection(args[3]);
            switch (command) {
                case "indexes" -> {
                    for (Document index : collection.listIndexes()) {
                        System.out.printf("INDEX %s keys=%s unique=%s%n", index.getString("name"),
                                ((Document) index.get("key")).toJson(JSON), Boolean.TRUE.equals(index.getBoolean("unique")));
                    }
                }
                case "plan" -> System.out.println(plan(collection, new Document("firstName", args[4])
                        .append("lastName", args[5])));
                case "plan-last-only" -> System.out.println(plan(collection, new Document("lastName", args[4])));
                case "plan-id" -> System.out.println(plan(collection, new Document("_id", args[4])));
                case "doc" -> {
                    Document found = collection.find(new Document("_id", args[4])).first();
                    System.out.println(found == null ? "DOC null" : "DOC " + found.toJson(JSON));
                }
                case "count" -> System.out.println("COUNT " + collection.countDocuments());
                case "drop" -> {
                    client.getDatabase(args[2]).drop();
                    System.out.println("DROPPED " + args[2]);
                }
                default -> {
                    System.err.println("comando desconocido: " + command);
                    System.exit(2);
                }
            }
        }
    }

    /** El plan ganador de la consulta, tal como lo decide MongoDB: se busca el tipo de recorrido y el indice usado. */
    private static String plan(MongoCollection<Document> collection, Document filter) {
        String explained = collection.find(filter).explain(ExplainVerbosity.QUERY_PLANNER).toJson(JSON);
        String winning = explained.contains("\"winningPlan\"") ? explained.substring(explained.indexOf("\"winningPlan\""))
                : explained;
        // El plan de rechazo (rejectedPlans) viene despues del ganador: se descarta para no confundir los dos.
        int rejected = winning.indexOf("\"rejectedPlans\"");
        if (rejected > 0) {
            winning = winning.substring(0, rejected);
        }
        Matcher index = Pattern.compile("\"indexName\"\\s*:\\s*\"([^\"]+)\"").matcher(winning);
        // Una busqueda por _id puede resolverse con EXPRESS_IXSCAN (MongoDB 8 en adelante): tambien es un recorrido por indice.
        String scan = winning.contains("COLLSCAN") ? "COLLSCAN" : winning.contains("IXSCAN") ? "IXSCAN" : "OTRO";
        return "PLAN " + scan + " index=" + (index.find() ? index.group(1) : "-");
    }
}
