package se.oscarwiklund.twlan2.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import se.oscarwiklund.twlan2.backend.service.BackupService;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication app = new SpringApplication(BackendApplication.class);
		// a restore marked in the admin panel is applied before the database opens
		app.addListeners((ApplicationListener<ApplicationEnvironmentPreparedEvent>) e -> BackupService.applyPendingRestore(e.getEnvironment()));
		app.run(args);
	}

}
