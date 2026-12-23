package com.procureai.auth.account;

import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface UserAccountRepository extends Repository<UserAccount, Long> {
    UserAccount save(UserAccount account);

    Optional<UserAccount> findByOrganizationIdAndEmail(Long organizationId, String email);
}
