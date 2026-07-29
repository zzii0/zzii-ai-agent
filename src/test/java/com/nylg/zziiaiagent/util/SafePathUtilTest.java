package com.nylg.zziiaiagent.util;

import com.nylg.zziiaiagent.constant.FileConstant;
import com.nylg.zziiaiagent.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SafePathUtilTest {

    @TempDir
    Path tempDir;

    @Test
    void resolveUnder_rejectsTraversal() {
        assertThrows(BusinessException.class,
                () -> SafePathUtil.resolveUnder(tempDir.toString(), "../secret.txt"));
        assertThrows(BusinessException.class,
                () -> SafePathUtil.resolveUnder(tempDir.toString(), "..\\secret.txt"));
    }

    @Test
    void resolveUnder_acceptsNestedRelative() {
        Path resolved = SafePathUtil.resolveUnder(tempDir.toString(), "a/b/c.txt");
        assertTrue(resolved.startsWith(tempDir.toAbsolutePath().normalize()));
        assertTrue(resolved.toString().replace('\\', '/').endsWith("a/b/c.txt"));
    }

    @Test
    void resolveUnder_rejectsBlank() {
        assertThrows(BusinessException.class,
                () -> SafePathUtil.resolveUnder(tempDir.toString(), "  "));
    }

    @Test
    void isUnderSaveDir_detectsOutside() {
        assertFalse(SafePathUtil.isUnderSaveDir("C:/Windows/System32/drivers/etc/hosts"));
        Path inside = Path.of(FileConstant.FILE_SAVE_DIR, "download", "x.jpg");
        assertTrue(SafePathUtil.isUnderSaveDir(inside.toString()));
    }
}
