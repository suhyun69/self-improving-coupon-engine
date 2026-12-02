package com.example.api.usecase;

import com.example.api.product.application.ProductService;
import com.example.api.product.domain.Product;
import com.example.api.usecase.product.RegisterProductUseCase;
import com.example.api.usecase.product.ReadProductUseCase;
import com.example.api.usecase.product.dto.ProductAppResponse;
import com.example.api.usecase.product.dto.RegisterProductAppRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 트랜잭션 경계가 유스케이스 계층에 있는지 검증한다.
 * 여러 도메인에 걸친 롤백은 {@code CommerceScenarioTest.placeOrderRollsBackStock} 이 HTTP 로 확인한다.
 */
@SpringBootTest
class TransactionBoundaryTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private RegisterProductUseCase registerProductUseCase;

    @Autowired
    private ReadProductUseCase readProductUseCase;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    @DisplayName("트랜잭션 없이 도메인 서비스를 직접 부르면 예외가 난다")
    void domainServiceRequiresCallerTransaction() {
        assertThatThrownBy(() -> productService.register("경계 밖", 1000, 1))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    @DisplayName("한 경계 안의 여러 쓰기는 중간에 실패하면 함께 롤백된다")
    void writesInOneBoundaryRollBackTogether() {
        ProductAppResponse product = registerProductUseCase.register(new RegisterProductAppRequest("롤백 대상", 1000, 5));
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> tx.execute(status -> {
            Product decreased = productService.decreaseStock(product.id(), 3);
            assertThat(decreased.getStock()).isEqualTo(2);
            throw new IllegalStateException("두 번째 도메인 작업 실패를 흉내낸다");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(readProductUseCase.readById(product.id()).stock()).isEqualTo(5);
    }
}
