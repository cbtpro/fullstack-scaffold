package com.scaffold.account.service.impl;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import lombok.RequiredArgsConstructor;

/** Uses the same generator as MyBatis-Plus for SQL statements that insert explicit IDs. */
@RequiredArgsConstructor
public class AssociationIds {
    private final IdentifierGenerator generator;

    long next(Object row) {
        return generator.nextId(row).longValue();
    }
}
