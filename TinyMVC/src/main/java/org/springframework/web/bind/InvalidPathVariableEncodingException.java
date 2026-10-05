package org.springframework.web.bind;

public class InvalidPathVariableEncodingException
          extends RuntimeException {

      public InvalidPathVariableEncodingException(
              String variableName, Throwable cause) {

          super("Invalid encoding for path variable: " + variableName, cause);
      }
  }