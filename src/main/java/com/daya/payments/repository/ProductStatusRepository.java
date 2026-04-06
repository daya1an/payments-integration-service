package com.daya.payments.repository;

import com.daya.payments.document.ProductStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ProductStatusRepository extends MongoRepository<ProductStatus, Long> {
}
