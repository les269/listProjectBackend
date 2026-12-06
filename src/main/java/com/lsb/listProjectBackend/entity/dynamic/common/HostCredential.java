package com.lsb.listProjectBackend.entity.dynamic.common;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/** 以 host 為單位、手動設定的請求憑證（headers 與 cookies），套用到該 host 的所有請求。 */
@Data
@Entity
@Table(name = "host_credential")
public class HostCredential implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "host", nullable = false)
    private String host;

    @Column(name = "headers", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private List<KeyValue> headers;

    @Column(name = "cookies", nullable = false)
    @JdbcTypeCode(SqlTypes.JSON)
    private List<KeyValue> cookies;

    @UpdateTimestamp
    @Column(name = "updated_time", nullable = false)
    private LocalDateTime updatedTime;
}
