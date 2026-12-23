package minnow.audit;

import com.android.tools.lint.client.api.IssueRegistry;
import com.android.tools.lint.client.api.Vendor;
import com.android.tools.lint.detector.api.Issue;
import java.util.List;

import static com.android.tools.lint.detector.api.ApiKt.CURRENT_API;

public final class Registry extends IssueRegistry {
    @Override public Vendor getVendor() { return new Vendor("Minnow"); }
    @Override public int getApi() { return CURRENT_API; }
    @Override public int getMinApi() { return CURRENT_API; }

    @Override public List<Issue> getIssues() {
        return List.of(LanguageDetector.KOTLIN, LanguageDetector.JAVA, LanguageDetector.UI,
                PackageRules.ANDROID, PackageRules.PLATFORM, PackageRules.CHESS, PackageRules.ENGINE);
    }
}
