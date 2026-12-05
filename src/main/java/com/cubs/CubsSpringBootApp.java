package com.cubs;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring configuration root.
 *
 * <p>Kept deliberately empty: component scanning starts here, so every feature package
 * under {@code com.cubs} is discovered without an explicit registration list that would
 * drift as the 14 use cases are added.</p>
 */
@SpringBootApplication
public class CubsSpringBootApp {
}
