package com.github.lunatrius.schematica.reference;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class Reference {
    public static final String MOD_ID = "{{ modId }}";
    public static final String MOD_NAME = "{{ modName }}";
    public static final String MOD_VERSION = "{{ modVersion }}";
    public static final String MINECRAFT_VERSION = "{{ minecraftVersion }}";

    public static Logger logger = LogManager.getLogger(Reference.MOD_ID);
}
