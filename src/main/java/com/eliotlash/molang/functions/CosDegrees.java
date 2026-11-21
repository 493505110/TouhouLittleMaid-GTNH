package com.eliotlash.molang.functions;

import com.eliotlash.mclib.math.IValue;
import com.eliotlash.mclib.math.functions.Function;

/** PORT: Molang lib's CosDegrees, which the vendored fork imports. */
public class CosDegrees extends Function {

    public CosDegrees(IValue[] values, String name) throws Exception {
        super(values, name);
    }

    @Override
    public int getRequiredArguments() {
        return 1;
    }

    @Override
    public double get() {
        return Math.cos(getArg(0) / 180.0D * Math.PI);
    }
}
