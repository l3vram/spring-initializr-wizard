package io.springinitio.initializr

import com.intellij.ide.util.projectWizard.ModuleBuilder
import com.intellij.openapi.module.ModuleType
import com.intellij.openapi.module.ModuleTypeManager
import com.intellij.openapi.roots.ModifiableRootModel

class SpringInitializrModuleBuilder : ModuleBuilder() {

    override fun getModuleType(): ModuleType<*> =
        ModuleTypeManager.getInstance().findByID("JAVA_MODULE")

    override fun getPresentableName(): String = "Spring Initializr Wizard"

    override fun getDescription(): String =
        "Generate a Spring Boot project using a Spring Initializr server."

    override fun setupRootModel(model: ModifiableRootModel) {
        // Placeholder until plan 004 wires real generation.
        doAddContentEntry(model)
    }
}
