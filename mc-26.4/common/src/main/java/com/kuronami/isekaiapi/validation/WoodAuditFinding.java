package com.kuronami.isekaiapi.validation;

import org.jetbrains.annotations.ApiStatus;

/**
 * One wood-set audit finding as shown by {@code /isekai validate}: the lowercase
 * kind label and the human-readable message. Loader-side audit implementations map
 * their native finding type onto this shape.
 */
@ApiStatus.Internal
public record WoodAuditFinding(String kind, String message) {}
