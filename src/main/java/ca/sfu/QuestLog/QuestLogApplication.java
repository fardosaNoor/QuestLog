package ca.sfu.QuestLog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class QuestLogApplication {

	public static void main(String[] args) {
		SpringApplication.run(QuestLogApplication.class, args);
	}

}
