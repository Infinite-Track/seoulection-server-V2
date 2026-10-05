package com.seoulection.identity.user.adapter.out.persistence.jpa;

import com.seoulection.identity.user.domain.model.User;
import com.seoulection.identity.user.application.port.out.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 사용자 저장소 포트({@link UserRepository})의 JPA <b>어댑터</b>.
 * Spring Data 리포지토리에 위임하고, 경계에서 도메인↔영속 엔티티를 변환한다.
 */
@Repository
@RequiredArgsConstructor
public class UserRepositoryImpl implements UserRepository {

    private final UserJpaRepository jpaRepository;

    @Override
    public User save(User user) {
        return jpaRepository.save(UserJpaEntity.fromDomain(user)).toDomain();
    }

    @Override
    public Optional<User> findById(Long id) {
        return jpaRepository.findById(id).map(UserJpaEntity::toDomain);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return jpaRepository.findByEmail(email).map(UserJpaEntity::toDomain);
    }

    @Override
    public boolean existsByEmail(String email) {
        return jpaRepository.existsByEmail(email);
    }

    @Override
    public Optional<User> findByAppleSubject(String appleSubject) {
        return jpaRepository.findByAppleSubject(appleSubject).map(UserJpaEntity::toDomain);
    }

    @Override
    public void delete(User user) {
        // deleteById → 활성 행을 로드(@SQLRestriction)해 remove → @SQLDelete가 UPDATE deleted_at 실행(soft-delete).
        jpaRepository.deleteById(user.id());
    }
}
