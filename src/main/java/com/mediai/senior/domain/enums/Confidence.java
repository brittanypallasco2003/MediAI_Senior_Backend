package com.mediai.senior.domain.enums;


/// Qué tan confiable es un dato leído de la receta.
///
/// - `HIGH`: se leyó bien; es el único que se usa.
/// - `LOW`: es dudoso.
/// - `ABSENT`: no está escrito en la receta.
public enum Confidence {
    HIGH,
    LOW,
    ABSENT,
}
