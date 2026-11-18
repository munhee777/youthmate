package com.youthmate.domain.user.repository;

import com.youthmate.domain.user.dto.ProfileView;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserProfileQueryMapper {

    Optional<ProfileView> findByUserId(long userId);
}
