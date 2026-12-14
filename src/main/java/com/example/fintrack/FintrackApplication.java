package com.example.fintrack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import com.example.fintrack.config.FintrackPropriedades;

// a configuração tipada fica registrada aqui, na classe principal, porque assim ela também
// existe nos testes de fatia (@WebMvcTest, @DataJpaTest), que sempre carregam esta classe
@SpringBootApplication
@EnableConfigurationProperties(FintrackPropriedades.class)
public class FintrackApplication {

	public static void main(String[] args) {
		SpringApplication.run(FintrackApplication.class, args);
	}

}
