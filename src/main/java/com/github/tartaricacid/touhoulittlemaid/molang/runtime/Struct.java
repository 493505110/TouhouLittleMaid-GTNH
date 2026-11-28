package com.github.tartaricacid.touhoulittlemaid.molang.runtime;

public interface Struct {

    /** Implementations must make property access safe when a struct is shared between evaluators. */
    Object getProperty(int name);

    void putProperty(int name, Object value);

    Struct copy();
}
