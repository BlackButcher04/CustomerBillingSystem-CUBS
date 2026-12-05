package com.cubs.core.ui;

import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

/**
 * Loads FXML documents with controllers supplied by Spring.
 *
 * <p>Every screen goes through here so that a controller can take constructor-injected
 * services, and so that a missing or misnamed resource fails with the offending path in the
 * message rather than a bare {@code NullPointerException}.</p>
 */
@Component
public class FxmlLoader {

    private final ApplicationContext context;

    public FxmlLoader(ApplicationContext context) {
        this.context = context;
    }

    /**
     * @param resource absolute classpath path, e.g. {@code /fxml/shell.fxml}
     */
    public <T> Loaded<T> load(String resource) {
        URL location = Objects.requireNonNull(
                getClass().getResource(resource), "No FXML resource at " + resource);

        FXMLLoader loader = new FXMLLoader(location);
        loader.setControllerFactory(context::getBean);

        try {
            Parent root = loader.load();
            return new Loaded<>(root, loader.getController());
        } catch (IOException failure) {
            throw new IllegalStateException("Could not load " + resource, failure);
        }
    }

    /**
     * @param root       the parsed node tree
     * @param controller the Spring-managed controller instance backing it
     */
    public record Loaded<T>(Parent root, T controller) {
    }
}
