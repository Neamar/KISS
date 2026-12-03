package fr.neamar.kiss.pojo;

import fr.neamar.kiss.db.ShortcutRecord;
import fr.neamar.kiss.normalizer.StringNormalizer;
import fr.neamar.kiss.utils.ShortcutUtil;
import fr.neamar.kiss.utils.UserHandle;

public final class ShortcutPojo extends PojoWithTags implements PojoWithPackageName {

    public static final String SCHEME = "shortcut://";
    public static final String OREO_PREFIX = "oreo-shortcut/";

    public final String packageName;
    public final String intentUri;// TODO: 15/10/18 Use boolean instead of prefix for Oreo shortcuts
    private final String componentName; // related component including user, for check of excluded apps
    private final boolean pinned; // pinned shortcut
    private final boolean dynamic; // dynamic shortcut
    private final boolean disabled;
    private final UserHandle userHandle;
    // short label shown in the menu of the app, also searchable; null when same as name
    private String menuName = null;
    private StringNormalizer.Result normalizedMenuName = null;

    public ShortcutPojo(UserHandle userHandle, ShortcutRecord shortcutRecord, String componentName, boolean pinned, boolean dynamic, boolean disabled) {
        super(ShortcutUtil.generateShortcutId(userHandle, shortcutRecord));
        this.packageName = shortcutRecord.packageName;
        this.intentUri = shortcutRecord.intentUri;
        this.componentName = componentName;
        this.pinned = pinned;
        this.dynamic = dynamic;
        this.disabled = disabled;
        this.userHandle = userHandle;
    }

    /**
     * Oreo shortcuts do not have a real intentUri, instead they have a shortcut id
     * and the Android system is responsible for safekeeping the Intent
     */
    public boolean isOreoShortcut() {
        return intentUri.contains(ShortcutPojo.OREO_PREFIX);
    }

    public String getOreoId() {
        // Oreo shortcuts encode their id in the unused intentUri field
        return intentUri.replace(ShortcutPojo.OREO_PREFIX, "");
    }

    public String getMenuName() {
        return menuName != null ? menuName : getName();
    }

    public StringNormalizer.Result getNormalizedMenuName() {
        return normalizedMenuName;
    }

    public void setMenuName(String menuName) {
        if (menuName != null && !menuName.equals(getName())) {
            this.menuName = menuName;
            this.normalizedMenuName = StringNormalizer.normalizeWithResult(menuName, false);
        } else {
            this.menuName = null;
            this.normalizedMenuName = null;
        }
    }

    public String getComponentName() {
        return componentName;
    }

    public boolean isPinned() {
        return pinned;
    }

    public boolean isDynamic() {
        return dynamic;
    }

    @Override
    public boolean isDisabled() {
        return disabled;
    }

    @Override
    public UserHandle getUserHandle() {
        // Pre-Oreo shortcuts are loaded without a user, they belong to the owner
        return userHandle == null ? UserHandle.OWNER : userHandle;
    }

    @Override
    public String getPackageName() {
        return this.packageName;
    }
}
