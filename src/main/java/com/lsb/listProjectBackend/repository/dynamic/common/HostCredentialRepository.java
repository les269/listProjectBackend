package com.lsb.listProjectBackend.repository.dynamic.common;

import com.lsb.listProjectBackend.entity.dynamic.common.HostCredential;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HostCredentialRepository extends JpaRepository<HostCredential, String> {
}
