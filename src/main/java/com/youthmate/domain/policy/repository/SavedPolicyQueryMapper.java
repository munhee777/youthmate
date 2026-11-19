package com.youthmate.domain.policy.repository;

import com.youthmate.domain.policy.dto.SavedPolicyRow;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SavedPolicyQueryMapper {

    List<SavedPolicyRow> findByUser(@Param("userId") long userId, @Param("today") LocalDate today,
                                    @Param("size") int size, @Param("offset") long offset);

    long countByUser(long userId);
}
