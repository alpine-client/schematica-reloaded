package com.github.lunatrius.schematica;

import com.github.lunatrius.schematica.proxy.CommonProxy;

public final class Schematica {
    /** Set by the loader entrypoint before anything else runs. */
    public static CommonProxy proxy;

    private Schematica() {}
}
