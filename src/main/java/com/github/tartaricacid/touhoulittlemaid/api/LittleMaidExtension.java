package com.github.tartaricacid.touhoulittlemaid.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** PORT: upstream api/LittleMaidExtension — discovered through FML's ASM data, without loading classes early. */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface LittleMaidExtension {}
