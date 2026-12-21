package com.zygo.wallet.repository;

import com.zygo.wallet.domain.WalletAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;

public interface WalletAccountRepository extends JpaRepository<WalletAccount, UUID> {}
