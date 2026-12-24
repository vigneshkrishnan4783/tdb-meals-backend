package in.tdb.meals.error;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends ApiException {

    public BusinessRuleException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }
}
