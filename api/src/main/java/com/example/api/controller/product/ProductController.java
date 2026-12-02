package com.example.api.controller.product;

import com.example.api.common.page.PageQuery;
import com.example.api.controller.dto.ErrorWebResponse;
import com.example.api.controller.dto.PageWebResponse;
import com.example.api.controller.product.dto.ProductWebResponse;
import com.example.api.controller.product.dto.RegisterProductWebRequest;
import com.example.api.usecase.product.ReadProductUseCase;
import com.example.api.usecase.product.RegisterProductUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@Tag(name = "2. Product", description = "상품")
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final RegisterProductUseCase registerProductUseCase;
    private final ReadProductUseCase readProductUseCase;

    public ProductController(RegisterProductUseCase registerProductUseCase, ReadProductUseCase readProductUseCase) {
        this.registerProductUseCase = registerProductUseCase;
        this.readProductUseCase = readProductUseCase;
    }

    @Operation(summary = "상품 등록")
    @ApiResponse(responseCode = "201", description = "등록됨")
    @ApiResponse(responseCode = "400", description = "검증 실패",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @PostMapping
    public ResponseEntity<ProductWebResponse> register(@Valid @RequestBody RegisterProductWebRequest request,
                                                       UriComponentsBuilder uriBuilder) {
        ProductWebResponse created = ProductWebResponse.from(registerProductUseCase.register(request.toAppRequest()));
        return ResponseEntity.created(uriBuilder.path("/api/products/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @Operation(summary = "상품 목록", description = "id 오름차순 페이지 조회")
    @GetMapping
    public PageWebResponse<ProductWebResponse> list(
            @Parameter(description = "페이지 번호(0부터)", example = "0") @RequestParam(required = false) Integer page,
            @Parameter(description = "페이지 크기(1~100, 기본 20)", example = "20") @RequestParam(required = false) Integer size) {
        return PageWebResponse.from(readProductUseCase.readAll(PageQuery.of(page, size)), ProductWebResponse::from);
    }

    @Operation(summary = "상품 조회")
    @ApiResponse(responseCode = "404", description = "상품 없음",
            content = @Content(schema = @Schema(implementation = ErrorWebResponse.class)))
    @GetMapping("/{id}")
    public ProductWebResponse get(@PathVariable Long id) {
        return ProductWebResponse.from(readProductUseCase.readById(id));
    }
}
