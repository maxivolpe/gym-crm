package com.gymcrm.integration.workload;

import com.gymcrm.dao.TraineeDao;
import com.gymcrm.dao.TrainerDao;
import com.gymcrm.dao.TrainingDao;
import com.gymcrm.dao.TrainingTypeDao;
import com.gymcrm.domain.Training;
import com.gymcrm.service.TrainingService;
import com.gymcrm.support.ApiFixtures;
import com.gymcrm.support.ApiFixtures.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.ServerSocket;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El broker NO esta (la direccion apunta a un puerto donde no escucha nadie): gym-crm es estricto, asi que ninguna
 * operacion que deba avisar se realiza, y las que no avisan siguen andando. Es lo que le pasaria al cliente de la API
 * si el broker estuviera caido.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:workloaddown;DB_CLOSE_DELAY=-1",
        "gymcrm.integration.workload.enabled=true",
        "gymcrm.integration.workload.send-timeout=1s",
        "spring.activemq.password=test-only-broker-password"})
@AutoConfigureMockMvc
class WorkloadBrokerDownIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    @DynamicPropertySource
    static void brokerThatIsNotThere(DynamicPropertyRegistry registry) throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        registry.add("spring.activemq.broker-url", () -> "tcp://localhost:" + closedPort);
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TrainingService trainingService;
    @Autowired
    private TraineeDao traineeDao;
    @Autowired
    private TrainerDao trainerDao;
    @Autowired
    private TrainingDao trainingDao;
    @Autowired
    private TrainingTypeDao trainingTypeDao;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private Account trainee;
    private Account trainer;

    @BeforeEach
    void setUp() throws Exception {
        String unique = UUID.randomUUID().toString().substring(0, 6);
        trainee = ApiFixtures.registerTrainee(mockMvc, "Ana", "Dw" + unique);
        trainer = ApiFixtures.registerTrainer(mockMvc, "Carlos", "Dw" + unique, "YOGA");
    }

    private ResultActions addTraining() throws Exception {
        return mockMvc.perform(post("/api/trainings").header("Authorization", trainee.bearer()).contentType(JSON)
                .content("{\"traineeUsername\":\"" + trainee.username() + "\",\"trainerUsername\":\""
                        + trainer.username() + "\",\"trainingName\":\"Sesion\",\"trainingDate\":\"2026-03-01\","
                        + "\"trainingDuration\":45}"));
    }

    /** Crea un training directo por los DAO (sin pasar por el servicio, que avisaria al broker caido). */
    private void seedTrainingWithoutNotice() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> trainingDao.create(new Training(
                traineeDao.findByUsername(trainee.username()).orElseThrow(),
                trainerDao.findByUsername(trainer.username()).orElseThrow(), "Sesion sembrada",
                trainingTypeDao.findByName("YOGA").orElseThrow(), LocalDate.of(2026, 3, 1), 45)));
    }

    private int storedTrainings() {
        return trainingService.getTraineeTrainings(trainee.username(), null, null, null, null).size();
    }

    @Test
    @DisplayName("con el broker caido el health de la app lo muestra: jms DOWN y la app DOWN (503)")
    void brokerCaido_elHealthLoMuestra() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.components.jms.status").value("DOWN"));
    }

    @Test
    @DisplayName("con el broker caido, agregar un training responde 503 y el training NO se crea")
    void brokerCaido_503YNoSeCreaElTraining() throws Exception {
        addTraining().andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value(containsString("broker de mensajeria")))
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")))
                .andExpect(jsonPath("$.transactionId").exists());

        assertThat(storedTrainings()).isZero();
    }

    @Test
    @DisplayName("con el broker caido, borrar un trainee CON trainings responde 503 y todo sigue en su lugar")
    void brokerCaido_noSeBorraElTraineeConTrainings() throws Exception {
        seedTrainingWithoutNotice();

        mockMvc.perform(delete("/api/trainees/{username}", trainee.username())
                .header("Authorization", trainee.bearer()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(containsString("La operacion no se realizo")));

        assertThat(storedTrainings()).as("el trainee y su training no se borraron").isEqualTo(1);
    }

    @Test
    @DisplayName("borrar un trainee SIN trainings no necesita al broker: responde 200")
    void brokerCaido_traineeSinTrainings_seBorra() throws Exception {
        mockMvc.perform(delete("/api/trainees/{username}", trainee.username())
                .header("Authorization", trainee.bearer())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("lo que no avisa al microservicio sigue funcionando con el broker caido (registro, login, consultas)")
    void brokerCaido_loQueNoAvisaFunciona() throws Exception {
        Account other = ApiFixtures.registerTrainee(mockMvc, "Luz", "Dw" + UUID.randomUUID().toString().substring(0, 6));

        assertThat(other.token()).isNotBlank();
        assertThat(storedTrainings()).isZero();
    }
}
