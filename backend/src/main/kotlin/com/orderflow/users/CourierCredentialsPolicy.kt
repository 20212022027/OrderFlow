package com.orderflow.users

object CourierCredentialsPolicy {

    const val MIN_ACCESS_CODE_LENGTH = 8
    const val MAX_ACCESS_CODE_LENGTH = 50

    const val MIN_PASSWORD_LENGTH = 12
    const val MAX_PASSWORD_LENGTH = 128

    private val accessCodePattern =
        Regex("[A-Za-z0-9_-]+")

    fun isValidAccessCode(accessCode: String): Boolean {

        return accessCode.length in
                MIN_ACCESS_CODE_LENGTH..MAX_ACCESS_CODE_LENGTH &&
                accessCodePattern.matches(accessCode)
    }

    fun isValidPassword(password: String): Boolean {

        return password.length in
                MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH &&
                password.isNotBlank()
    }
}