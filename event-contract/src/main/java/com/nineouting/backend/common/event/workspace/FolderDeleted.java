package com.nineouting.backend.common.event.workspace;

import java.util.List;

/**
 * workspace-service → meeting·minutes-service: 폴더(하위 폴더 포함)가 삭제됐다.
 * 받는 쪽은 이 폴더들의 회의·회의록을 지운다 (REQ-058). minutes는 ai-service 챗봇 복사본도 지운다.
 *
 * @param folderIds        삭제된 폴더와 그 하위 폴더 전부
 * @param workspaceDeleted 워크스페이스를 지워서 그 안의 폴더 전부가 지워졌다 (REQ-138). meeting은 워크스페이스 STT 용어도
 *                         지운다 (REQ-225). 이 칸이 없던 예전 메시지는 null이므로 받는 쪽은 Boolean.TRUE.equals로 본다
 */
public record FolderDeleted(Long workspaceId, List<Long> folderIds, Boolean workspaceDeleted) {

    public static final String TYPE = "FolderDeleted";
    public static final String TOPIC = "workspace.folder-deleted";

    /** 폴더만 지웠다 */
    public FolderDeleted(Long workspaceId, List<Long> folderIds) {
        this(workspaceId, folderIds, false);
    }
}
