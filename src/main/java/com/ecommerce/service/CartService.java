package com.ecommerce.service;

import com.ecommerce.dto.request.AddToCartRequest;
import com.ecommerce.dto.response.CartItemResponse;
import com.ecommerce.dto.response.CartResponse;
import com.ecommerce.entity.CartItem;
import com.ecommerce.entity.Product;
import com.ecommerce.entity.User;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.repository.CartItemRepository;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.UserRepository;
import com.ecommerce.security.AuthenticatedUserProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final AuthenticatedUserProvider authenticatedUserProvider;

    public CartResponse getCart() {
        Long userId = currentUserId();
        List<CartItem> items = cartItemRepository.findByUserId(userId);
        return toCartResponse(items);
    }

    public CartResponse addToCart(AddToCartRequest request) {
        Long userId = currentUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Product product = productRepository.findById(request.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id: " + request.getProductId()));

        CartItem existing = cartItemRepository
                .findByUserIdAndProductId(userId, request.getProductId())
                .orElse(null);

        int requestedTotal = request.getQuantity() + (existing != null ? existing.getQuantity() : 0);

        if (product.getStockQty() < requestedTotal) {
            throw new InsufficientStockException(
                    "Only " + product.getStockQty() + " unit(s) of " + product.getName() + " available");
        }

        if (existing != null) {
            existing.setQuantity(requestedTotal);
            cartItemRepository.save(existing);
        } else {
            CartItem newItem = CartItem.builder()
                    .user(user)
                    .product(product)
                    .quantity(request.getQuantity())
                    .build();
            cartItemRepository.save(newItem);
        }

        return getCart();
    }

    public CartResponse updateQuantity(Long cartItemId, Integer quantity) {
        Long userId = currentUserId();
        CartItem item = cartItemRepository.findById(cartItemId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));

        if (!item.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Cart item not found");
        }

        if (item.getProduct().getStockQty() < quantity) {
            throw new InsufficientStockException(
                    "Only " + item.getProduct().getStockQty() + " unit(s) of "
                            + item.getProduct().getName() + " available");
        }

        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return getCart();
    }

    public CartResponse removeItem(Long cartItemId) {
        Long userId = currentUserId();
        CartItem item = cartItemRepository.findById(cartItemId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item not found"));

        if (!item.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Cart item not found");
        }

        cartItemRepository.delete(item);
        return getCart();
    }

    public void clearCart() {
        Long userId = currentUserId();
        cartItemRepository.deleteByUserId(userId);
    }

    private Long currentUserId() {
        String email = authenticatedUserProvider.getCurrentUserEmail();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"))
                .getId();
    }

    private CartResponse toCartResponse(List<CartItem> items) {
        List<CartItemResponse> itemResponses = items.stream()
                .map(item -> CartItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProduct().getId())
                        .productName(item.getProduct().getName())
                        .price(item.getProduct().getPrice())
                        .quantity(item.getQuantity())
                        .availableStock(item.getProduct().getStockQty())
                        .subtotal(item.getProduct().getPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                        .build())
                .toList();

        BigDecimal total = itemResponses.stream()
                .map(CartItemResponse::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        int totalItems = itemResponses.stream().mapToInt(CartItemResponse::getQuantity).sum();

        return CartResponse.builder()
                .items(itemResponses)
                .totalAmount(total)
                .totalItems(totalItems)
                .build();
    }
}
