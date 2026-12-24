package ma.ensasafi.medilink;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableJpaRepositories(basePackages = "ma.ensasafi.medilink.domain.repository")
@EnableScheduling
public class MediLinkApplication {

    public static void main(String[] args) {
        SpringApplication.run(MediLinkApplication.class, args);
    }
}
