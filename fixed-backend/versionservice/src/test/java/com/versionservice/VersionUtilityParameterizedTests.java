package com.versionservice;

import com.versionservice.dto.SnapshotRequestDto;
import com.versionservice.entity.Snapshot;
import com.versionservice.mapper.SnapshotMapper;
import com.versionservice.util.HashUtil;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class VersionUtilityParameterizedTests {

    @ParameterizedTest(name = "sha256 input case {index}")
    @MethodSource("hashInputs")
    void hashUtilProducesStableHashes(String input) {
        String hash = HashUtil.sha256(input);

        assertThat(hash).hasSize(64);
        assertThat(HashUtil.sha256(input)).isEqualTo(hash);
    }

    @ParameterizedTest(name = "snapshot mapper request case {index}")
    @MethodSource("snapshotRequests")
    void snapshotMapperMapsRequestToEntity(int index) {
        SnapshotRequestDto dto = new SnapshotRequestDto();
        dto.setProjectId(index);
        dto.setFileId(index * 10);
        dto.setAuthorId(index * 100);
        dto.setMessage("message-" + index);
        dto.setContent("content-" + index);
        dto.setParentSnapshotId(index - 1);
        dto.setBranch(index % 2 == 0 ? "main" : "feature-" + index);
        dto.setTag("tag-" + index);

        Snapshot snapshot = SnapshotMapper.toEntity(dto);

        assertThat(snapshot.getProjectId()).isEqualTo(index);
        assertThat(snapshot.getFileId()).isEqualTo(index * 10);
        assertThat(snapshot.getAuthorId()).isEqualTo(index * 100);
        assertThat(snapshot.getBranch()).isEqualTo(dto.getBranch());
        assertThat(snapshot.getTag()).isEqualTo("tag-" + index);
    }

    static Stream<String> hashInputs() {
        return IntStream.rangeClosed(1, 20).mapToObj(i -> "version-hash-input-" + i);
    }

    static Stream<Integer> snapshotRequests() {
        return IntStream.rangeClosed(1, 17).boxed();
    }
}
