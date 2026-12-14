package com.ud4.skateco.domain.model

enum class UserRole {
    GUEST,
    USER,
    ADMIN;

    companion object {
        fun fromApiRole(raw: String?): UserRole = when (raw?.uppercase()) {
            "ADMIN" -> ADMIN
            "USER" -> USER
            else -> GUEST
        }
    }
}
