package com.example.testgate;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
		"testgate.mssql.url=jdbc:h2:mem:testgate-procedures;MODE=MSSQLServer;DB_CLOSE_DELAY=-1",
		"testgate.mssql.driver-class-name=org.h2.Driver",
		"testgate.mssql.username=sa",
		"testgate.mssql.password=",
		"testgate.registry.url=jdbc:h2:mem:testgate-registry;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
		"testgate.registry.driver-class-name=org.h2.Driver",
		"testgate.registry.username=sa",
		"testgate.registry.password=",
		"testgate.registry.initialize-schema=false",
		"testgate.listener.enabled=false",
		"testgate.mail.enabled=false" })
class TestGateApplicationTests {

	@Test
	void contextLoads() {
	}

}
