package com.smartbank.account.service;

import java.math.BigInteger;
import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/**
 * Génère des IBAN marocains FICTIFS mais au format valide (28 caractères) :
 * MA + 2 chiffres de contrôle + RIB de 24 chiffres
 * (code banque 3 + code ville 3 + n° de compte 16 + clé RIB 2).
 * Le code banque 999 n'existe pas : aucune confusion possible avec un vrai compte.
 */
@Component
public class IbanGenerator {

    static final String COUNTRY = "MA";
    static final String BANK_CODE = "999";
    static final String CITY_CODE = "780";
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);

    private final SecureRandom random = new SecureRandom();

    public String generate() {
        StringBuilder accountNumber = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            accountNumber.append(random.nextInt(10));
        }
        String ribWithoutKey = BANK_CODE + CITY_CODE + accountNumber;
        String rib = ribWithoutKey + ribKey(ribWithoutKey);
        return COUNTRY + checkDigits(rib) + rib;
    }

    /** Vérification ISO 13616 (mod 97 == 1). */
    public static boolean isValid(String iban) {
        if (iban == null) {
            return false;
        }
        String s = normalize(iban);
        if (!s.matches("^MA[0-9]{26}$")) {
            return false;
        }
        return mod97(s.substring(4) + s.substring(0, 4)) == 1;
    }

    /** Majuscules, sans espaces : "ma64 9997..." -> "MA649997...". */
    public static String normalize(String iban) {
        return iban == null ? null : iban.replace(" ", "").toUpperCase();
    }

    private static String ribKey(String ribWithoutKey) {
        int key = 97 - new BigInteger(ribWithoutKey + "00").mod(NINETY_SEVEN).intValue();
        return String.format("%02d", key);
    }

    private static String checkDigits(String bban) {
        int check = 98 - mod97(bban + COUNTRY + "00");
        return String.format("%02d", check);
    }

    private static int mod97(String value) {
        StringBuilder numeric = new StringBuilder();
        for (char c : value.toCharArray()) {
            numeric.append(Character.isLetter(c) ? String.valueOf(c - 'A' + 10) : String.valueOf(c));
        }
        return new BigInteger(numeric.toString()).mod(NINETY_SEVEN).intValue();
    }
}
