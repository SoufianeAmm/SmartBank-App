package com.smartbank.account.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class IbanGeneratorTest {

    private final IbanGenerator generator = new IbanGenerator();

    @Test
    void generatesValidMoroccanIban() {
        String iban = generator.generate();

        assertThat(iban).hasSize(28).startsWith("MA").matches("^MA[0-9]{26}$");
        assertThat(iban.substring(4, 7)).isEqualTo(IbanGenerator.BANK_CODE);
        assertThat(IbanGenerator.isValid(iban)).isTrue();
    }

    @Test
    void detectsTamperedIban() {
        String iban = generator.generate();
        char last = iban.charAt(iban.length() - 1);
        String tampered = iban.substring(0, iban.length() - 1) + (last == '9' ? '0' : (char) (last + 1));

        assertThat(IbanGenerator.isValid(tampered)).isFalse();
        assertThat(IbanGenerator.isValid("FR7630006000011234567890189")).isFalse();
        assertThat(IbanGenerator.isValid(null)).isFalse();
    }

    @Test
    void normalizeAcceptsSpacesAndLowerCase() {
        String iban = generator.generate();
        String formatted = iban.toLowerCase().replaceAll("(.{4})", "$1 ");

        assertThat(IbanGenerator.normalize(formatted)).isEqualTo(iban);
        assertThat(IbanGenerator.isValid(formatted)).isTrue();
    }

    @Test
    void generatesDistinctIbans() {
        Set<String> ibans = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            ibans.add(generator.generate());
        }
        assertThat(ibans).hasSize(100);
    }
}
