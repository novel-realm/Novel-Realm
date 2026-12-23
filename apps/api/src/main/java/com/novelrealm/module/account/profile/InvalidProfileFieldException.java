package com.novelrealm.module.account.profile;

/** A profile field is invalid once read, such as a language tag of another shape. */
class InvalidProfileFieldException extends com.novelrealm.platform.web.ApiException {

    private static final long serialVersionUID = 1L;

    InvalidProfileFieldException(com.novelrealm.platform.web.ErrorKind code) {
        super(code);
    }
}
