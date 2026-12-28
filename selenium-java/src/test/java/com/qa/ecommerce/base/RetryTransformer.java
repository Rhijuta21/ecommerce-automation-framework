package com.qa.ecommerce.base;

import org.testng.IAnnotationTransformer;
import org.testng.annotations.ITestAnnotation;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Attaches {@link RetryAnalyzer} to every @Test automatically, so individual
 * test classes don't each need {@code retryAnalyzer = RetryAnalyzer.class}
 * repeated on every method. Registered via testng-regression.xml's
 * &lt;listeners&gt; block.
 */
public class RetryTransformer implements IAnnotationTransformer {

    @Override
    public void transform(ITestAnnotation annotation, Class testClass, Constructor testConstructor, Method testMethod) {
        annotation.setRetryAnalyzer(RetryAnalyzer.class);
    }
}
