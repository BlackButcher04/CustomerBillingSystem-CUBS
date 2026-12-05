package com.cubs;

import com.cubs.core.ui.SceneRouter;
import javafx.application.Application;
import javafx.stage.Stage;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * JavaFX application that owns the Spring context.
 *
 * <p>Lifecycle: Spring is built in {@link #init()} (which runs off the JavaFX thread), the
 * window is created in {@link #start(Stage)} on the JavaFX thread, and the context is closed
 * on {@link #stop()} so Hikari and Hibernate shut down cleanly instead of leaving the
 * Firebird attachment open.</p>
 */
public class CubsApplication extends Application {

    private ConfigurableApplicationContext context;

    static void launchApp(String[] args) {
        Application.launch(CubsApplication.class, args);
    }

    @Override
    public void init() {
        String[] rawArgs = getParameters().getRaw().toArray(String[]::new);
        context = new SpringApplicationBuilder(CubsSpringBootApp.class)
                .web(WebApplicationType.NONE)
                .headless(false)
                .run(rawArgs);
    }

    @Override
    public void start(Stage primaryStage) {
        SceneRouter router = context.getBean(SceneRouter.class);
        // A database with no accounts opens on first-run setup instead of sign-in.
        router.start(primaryStage, context.getBean(com.cubs.iam.auth.FirstRunService.class).isSetupRequired());
        primaryStage.show();
    }

    @Override
    public void stop() {
        if (context != null) {
            context.close();
        }
    }
}
