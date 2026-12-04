package com.teamflow.auth.validation;

import java.nio.charset.StandardCharsets;

/**
 * Règles sur les mots de passe, regroupées en un seul endroit.
 *
 * BCrypt, l'algorithme qui protège les mots de passe, ne lit que les 72 premiers octets
 * du mot de passe. Au-delà, soit il tronquerait silencieusement (le mot de passe serait alors plus
 * faible que ce que l'utilisateur croit), soit il refuse. On refuse donc explicitement les mots de
 * passe trop longs, avec un message clair.
 *
 * La limite porte sur des octets UTF-8 et non sur des caractères : un accent ou un emoji
 * occupe plus d'un octet.
 */

public final class PasswordRules {

    public static final int MIN_LENGTH = 8;

    public static final int MAX_BYTES = 72;

    private PasswordRules(){

    }

    public static boolean exceedsMaxBytes(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES;
    }
}