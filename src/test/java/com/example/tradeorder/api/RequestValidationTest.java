package com.example.tradeorder.api;

import com.example.tradeorder.account.CreateAccountRequest;
import com.example.tradeorder.account.DepositRequest;
import com.example.tradeorder.order.PlaceOrderRequest;
import com.example.tradeorder.order.Side;
import com.example.tradeorder.user.CreateUserRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void rejectsInvalidUserEmailAndBlankName() {
        var violations = validator.validate(new CreateUserRequest("not-an-email", " "));
        assertThat(violations).hasSize(2);
    }

    @Test
    void rejectsNonPositiveOrOverScaleDeposit() {
        assertThat(validator.validate(new DepositRequest(new BigDecimal("0.0000")))).isNotEmpty();
        assertThat(validator.validate(new DepositRequest(new BigDecimal("1.12345")))).isNotEmpty();
    }

    @Test
    void rejectsPriceWithMoreThanFourFractionalDigits() {
        var request = new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.12345"), new BigDecimal("1"));
        assertThat(validator.validate(request)).isNotEmpty();
    }

    @Test
    void rejectsFractionalAndNonPositiveShareQuantities() {
        assertThat(validator.validate(new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"),
                new BigDecimal("1.5")))).isNotEmpty();
        assertThat(validator.validate(new PlaceOrderRequest("AAPL", Side.BUY, new BigDecimal("10.0000"),
                BigDecimal.ZERO))).isNotEmpty();
    }

    @Test
    void acceptsThreeLetterCurrency() {
        assertThat(validator.validate(new CreateAccountRequest("USD"))).isEmpty();
        assertThat(validator.validate(new CreateAccountRequest("US"))).isNotEmpty();
    }
}
