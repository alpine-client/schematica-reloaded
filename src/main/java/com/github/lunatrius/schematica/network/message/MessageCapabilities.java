package com.github.lunatrius.schematica.network.message;

import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.printer.SchematicPrinter;
import com.github.lunatrius.schematica.reference.Reference;
import net.minecraft.network.PacketBuffer;

import java.io.IOException;

public class MessageCapabilities implements ClientboundMessage {
    public boolean isPrinterEnabled;
    public boolean isSaveEnabled;
    public boolean isLoadEnabled;

    public MessageCapabilities() {
        this(false, false, false);
    }

    public MessageCapabilities(final boolean isPrinterEnabled, final boolean isSaveEnabled, final boolean isLoadEnabled) {
        this.isPrinterEnabled = isPrinterEnabled;
        this.isSaveEnabled = isSaveEnabled;
        this.isLoadEnabled = isLoadEnabled;
    }

    @Override
    public void read(final PacketBuffer buf) throws IOException {
        this.isPrinterEnabled = buf.readBoolean();
        this.isSaveEnabled = buf.readBoolean();
        this.isLoadEnabled = buf.readBoolean();
    }

    @Override
    public void write(final PacketBuffer buf) {
        buf.writeBoolean(this.isPrinterEnabled);
        buf.writeBoolean(this.isSaveEnabled);
        buf.writeBoolean(this.isLoadEnabled);
    }

    @Override
    public ServerboundMessage handle() {
        SchematicPrinter.INSTANCE.setEnabled(this.isPrinterEnabled);
        Schematica.proxy.isSaveEnabled = this.isSaveEnabled;
        Schematica.proxy.isLoadEnabled = this.isLoadEnabled;

        Reference.logger.info("Server capabilities{printer={}, save={}, load={}}", this.isPrinterEnabled, this.isSaveEnabled, this.isLoadEnabled);

        return null;
    }
}
