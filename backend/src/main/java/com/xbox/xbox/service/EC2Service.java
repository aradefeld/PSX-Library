package com.xbox.xbox.service;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.ec2.Ec2Client;
import software.amazon.awssdk.services.ec2.model.DescribeInstancesRequest;
import software.amazon.awssdk.services.ec2.model.DescribeInstancesResponse;
import software.amazon.awssdk.services.ec2.model.Instance;

import java.util.List;

public class EC2Service {

    private final Ec2Client ec2Client;

    public EC2Service(String accessKeyId, String secretAccessKey, String region) {
        AwsBasicCredentials awsCreds = AwsBasicCredentials.create(accessKeyId, secretAccessKey);
        this.ec2Client = Ec2Client.builder()
                .credentialsProvider(StaticCredentialsProvider.create(awsCreds))
                .region(Region.of(region))
                .build();
    }

    public void listInstances() {
        DescribeInstancesRequest request = DescribeInstancesRequest.builder().build();
        DescribeInstancesResponse response = ec2Client.describeInstances(request);

        List<Instance> instances = response.reservations().stream()
                .flatMap(reservation -> reservation.instances().stream())
                .toList();

        instances.forEach(instance -> {
            System.out.println("Instance ID: " + instance.instanceId());
            System.out.println("State: " + instance.state().nameAsString());
            System.out.println("Public DNS: " + instance.publicDnsName());
        });
    }
}