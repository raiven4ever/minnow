package minnow.audit;

import com.android.tools.lint.client.api.UElementHandler;
import com.android.tools.lint.detector.api.*;
import com.intellij.psi.*;
import org.jetbrains.uast.*;
import org.jetbrains.uast.visitor.AbstractUastVisitor;

import java.util.List;

public final class LanguageDetector extends Detector implements SourceCodeScanner {
    static final Issue KOTLIN = rule("KotlinRequiresCompose",
            "Kotlin files must use Compose directly. Move non-Compose code to Java.");
    static final Issue JAVA = rule("JavaForbidsCompose",
            "Use Kotlin for code that directly references Compose.");
    static final Issue UI = rule("BackendForbidsUI",
            "Keep Android views and widgets out of the Java backend.");

    static Issue rule(String id, String message) {
        return Issue.create(id, id, message, Category.CORRECTNESS, 8, Severity.FATAL,
                new Implementation(LanguageDetector.class, Scope.JAVA_FILE_SCOPE));
    }

    @Override public List<Class<? extends UElement>> getApplicableUastTypes() {
        return List.of(UFile.class);
    }

    @Override public UElementHandler createUastHandler(JavaContext context) {
        return new UElementHandler() {
            @Override public void visitFile(UFile file) {
                boolean kotlin = context.file.getName().endsWith(".kt");
                if (!kotlin && !context.file.getName().endsWith(".java")) return;
                Usage usage = new Usage(file.getPackageName());
                file.accept(usage);
                usage.dependencies.violations.forEach((issue, name) ->
                        context.report(issue, Location.create(context.file),
                                issue.getExplanation(TextFormat.TEXT) + " Found " + name));
                if (kotlin) {
                    if (!usage.compose) report(KOTLIN);
                    return;
                }
                if (usage.compose) report(JAVA);
                if (!context.isTestSource() && usage.views) report(UI);
            }

            private void report(Issue issue) {
                context.report(issue, Location.create(context.file),
                        issue.getExplanation(TextFormat.TEXT));
            }
        };
    }

    private static final class Usage extends AbstractUastVisitor {
        private final PackageRules dependencies;
        boolean compose, views;

        Usage(String packageName) {
            dependencies = new PackageRules(packageName);
        }

        private void check(String name) {
            if (name == null) return;
            dependencies.check(name);
            compose |= name.startsWith("androidx.compose.") || name.startsWith("androidx.activity.compose.")
                    || name.startsWith("androidx.lifecycle.compose.") || name.startsWith("androidx.navigation.compose.");
            views |= name.startsWith("android.widget.") || name.startsWith("android.view.")
                    || name.startsWith("android.app.AlertDialog");
        }

        private void symbol(PsiElement element) {
            if (element instanceof PsiClass cls) check(cls.getQualifiedName());
            else if (element instanceof PsiMember member) symbol(member.getContainingClass());
        }

        private void type(PsiType type) {
            if (type instanceof PsiClassType cls) {
                symbol(cls.resolve());
                for (PsiType parameter : cls.getParameters()) type(parameter);
            } else if (type instanceof PsiArrayType array) type(array.getComponentType());
            else if (type instanceof PsiWildcardType wildcard) type(wildcard.getBound());
        }

        @Override public boolean visitImportStatement(UImportStatement node) {
            // An unused Java import still creates a compile dependency. It cannot prove Compose use.
            if (node.getSourcePsi() instanceof PsiImportStatementBase statement) {
                PsiJavaCodeReferenceElement ref = statement.getImportReference();
                if (ref != null) dependencies.check(ref.getQualifiedName());
            }
            return true;
        }

        @Override public boolean visitElement(UElement node) {
            if (node instanceof UAnnotation annotation) check(annotation.getQualifiedName());
            else if (node instanceof UVariable variable) type(variable.getType());
            else if (node instanceof UMethod method) type(method.getReturnType());
            else if (node instanceof UTypeReferenceExpression ref) type(ref.getType());
            else if (node instanceof UResolvable ref) symbol(ref.resolve());
            return false;
        }
    }
}
