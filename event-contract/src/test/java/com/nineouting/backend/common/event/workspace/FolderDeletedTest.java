package com.nineouting.backend.common.event.workspace;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class FolderDeletedTest {

    @Test
    void 폴더만_지우면_워크스페이스_삭제가_아니다() {
        assertThat(new FolderDeleted(1L, List.of(2L)).workspaceDeleted()).isFalse();
        assertThat(new FolderDeleted(1L, List.of(2L), null).workspaceDeleted()).isNull();
        assertThat(new FolderDeleted(1L, List.of(2L, 3L), true).workspaceDeleted()).isTrue();
    }
}
