package com.bizkit.common.config;

import com.bizkit.undo.UndoManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Makes the app's one Undo stack available to every service. The order and
 * floor services push onto it; the undo endpoints (#16) pop from it.
 */
@Configuration
public class UndoConfig {

    @Bean
    public UndoManager undoManager() {
        return new UndoManager();
    }
}
