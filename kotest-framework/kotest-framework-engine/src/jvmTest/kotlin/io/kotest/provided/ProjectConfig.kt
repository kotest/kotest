package io.kotest.provided

import io.kotest.core.config.AbstractProjectConfig

/**
 * A project config discoverable on the test classpath through the well-known
 * [ProjectConfigLoader.DEFAULT_CONFIG_FQN] location. It deliberately configures
 * nothing, so any setting that takes effect must come from a config given to
 * [io.kotest.engine.TestEngineLauncher.withProjectConfig].
 */
class ProjectConfig : AbstractProjectConfig()
